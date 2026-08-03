package com.avnagems.api.payment;

import com.avnagems.api.common.ApiException;
import com.avnagems.api.payment.dto.CapturedPayment;
import com.avnagems.api.payment.dto.RefundInfo;
import com.fasterxml.jackson.databind.JsonNode;
import java.math.BigDecimal;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Idempotent Razorpay webhook processing (LLD-3) — the primary payment
 * confirmation path.
 *
 * <p>Processing order is strict and security-critical:</p>
 * <ol>
 *   <li><b>Signature gate</b> — the HMAC-SHA256 of the exact raw body is
 *       verified BEFORE any payload parsing or state change. An invalid
 *       signature throws {@code WEBHOOK_SIGNATURE_INVALID} (400) leaving
 *       every row in {@code orders}, {@code payments}, {@code product_variants},
 *       {@code coupons}, and {@code processed_webhook_events} unchanged.</li>
 *   <li><b>Idempotency gate</b> — a single-row INSERT into
 *       {@code processed_webhook_events} inside the processing transaction;
 *       a duplicate event id violates the PK and short-circuits to a
 *       no-op HTTP 200.</li>
 *   <li><b>Dispatch</b> — {@code payment.captured}/{@code order.paid} →
 *       confirmPaid; {@code payment.failed} → markFailed;
 *       {@code refund.processed} → markRefunded; unknown event types are
 *       acknowledged and ignored.</li>
 * </ol>
 *
 * <p>HTTP 200 is returned only after this transaction commits durably. Any
 * pre-commit failure propagates out of the {@code @Transactional} proxy,
 * rolling back everything — including the ledger insert — and surfaces as
 * 5xx so Razorpay retries the event (Requirements 1.11).</p>
 */
@Service
public class WebhookService {

    private static final Logger log = LoggerFactory.getLogger(WebhookService.class);

    private final SignatureVerifier verifier;
    private final JdbcTemplate jdbc;
    private final ObjectMapper objectMapper;
    private final PaymentRepository paymentRepository;
    private final PaymentService paymentService;

    public WebhookService(SignatureVerifier verifier,
                          JdbcTemplate jdbc,
                          ObjectMapper objectMapper,
                          PaymentRepository paymentRepository,
                          PaymentService paymentService) {
        this.verifier = verifier;
        this.jdbc = jdbc;
        this.objectMapper = objectMapper;
        this.paymentRepository = paymentRepository;
        this.paymentService = paymentService;
    }

    /**
     * Handles one raw webhook delivery.
     *
     * @param rawBody         the request body EXACTLY as received — never
     *                        re-serialized; the HMAC is computed over these bytes
     * @param signatureHeader the {@code X-Razorpay-Signature} header (may be
     *                        null/blank → signature mismatch → 400)
     * @param eventIdHeader   the optional {@code X-Razorpay-Event-Id} header;
     *                        when absent a deterministic payload-derived id is used
     * @throws ApiException {@code WEBHOOK_SIGNATURE_INVALID} (400) on signature
     *                      mismatch, before any parsing or state change
     */
    @Transactional
    public void handleWebhook(String rawBody, String signatureHeader, String eventIdHeader) {
        // 1. SIGNATURE GATE — before any payload parsing or state change.
        if (!verifier.verifyWebhookSignature(rawBody, signatureHeader)) {
            // Logged as a warning so ops alerting can key off this message.
            log.warn("ALERT: Razorpay webhook signature mismatch — request rejected, nothing processed");
            throw new ApiException(HttpStatus.BAD_REQUEST, "WEBHOOK_SIGNATURE_INVALID",
                    "webhook signature verification failed");
        }

        // Parsing happens only after the signature proved the payload authentic.
        JsonNode root = parse(rawBody);
        String eventType = root.path("event").asText("");
        String eventId = resolveEventId(eventIdHeader, root, eventType, rawBody);

        // 2. IDEMPOTENCY GATE — single-row insert, the PK is the guard.
        try {
            jdbc.update("INSERT INTO processed_webhook_events (event_id, event_type) VALUES (?, ?)",
                    eventId, eventType);
        } catch (DuplicateKeyException dup) {
            log.info("webhook event {} ({}) already processed — no-op", eventId, eventType);
            return; // duplicate delivery → HTTP 200 no-op
        }

        // 3. DISPATCH on event type.
        switch (eventType) {
            case "payment.captured", "order.paid" -> confirmPaid(root);
            case "payment.failed" -> markFailed(root);
            case "refund.processed" -> markRefunded(root);
            default -> log.info("webhook event type '{}' acknowledged and ignored", eventType);
        }
        // 200 is returned by the controller ONLY if this transaction commits
        // durably; any exception above rolls back everything (ledger insert
        // included) and surfaces as 5xx so Razorpay retries.
    }

    // ------------------------------------------------------------------
    // Dispatch targets — confirmPaid/markFailed/markRefunded delegate to
    // the SHARED cores in PaymentService (LLD-3), the same methods the
    // reconciliation poll (task 7.10) invokes.
    // ------------------------------------------------------------------

    /**
     * {@code payment.captured} / {@code order.paid} — extracts the captured
     * payment entity fields (payment id, method) plus the full raw event as
     * the payload to persist, and delegates to
     * {@link PaymentService#confirmPaid} — the shared, status-guarded,
     * exactly-once confirmation core. Runs inside this handler's transaction,
     * so a confirmation failure rolls back the ledger insert too and Razorpay
     * retries.
     */
    void confirmPaid(JsonNode root) {
        Long orderId = resolveOrderId(root);
        if (orderId == null) {
            log.error("ALERT: payment.captured/order.paid webhook matches no local payment row "
                    + "(razorpay order id '{}') — acknowledged; manual review required",
                    entity(root, "payment").path("order_id").asText(""));
            return;
        }
        JsonNode payment = entity(root, "payment");
        paymentService.confirmPaid(orderId, new CapturedPayment(
                textOrNull(payment, "id"), textOrNull(payment, "method"), root));
    }

    /**
     * {@code payment.failed} — delegates to the shared status-guarded
     * {@link PaymentService#markFailed} (PENDING_PAYMENT → PAYMENT_FAILED).
     */
    void markFailed(JsonNode root) {
        Long orderId = resolveOrderId(root);
        if (orderId == null) {
            log.warn("payment.failed webhook matches no local payment row (razorpay order id '{}') "
                    + "— acknowledged and ignored", entity(root, "payment").path("order_id").asText(""));
            return;
        }
        paymentService.markFailed(orderId);
    }

    /**
     * {@code refund.processed} — extracts the refund entity
     * ({@code payload.refund.entity}: id, amount in paise → rupees,
     * payment_id), resolves the local order via the payment row, and
     * delegates to the shared idempotent
     * {@link PaymentService#markRefunded} (PAID/DELIVERED → REFUNDED plus
     * refund id/amount on the payment). An unmatched refund is alert-logged
     * and acknowledged (Requirement 1.15).
     */
    void markRefunded(JsonNode root) {
        JsonNode refund = entity(root, "refund");
        String refundId = textOrNull(refund, "id");
        String razorpayPaymentId = textOrNull(refund, "payment_id");

        Long orderId = resolveOrderIdForRefund(razorpayPaymentId, refundId);
        if (orderId == null) {
            // The refund webhook may also carry the payment entity under
            // payload.payment — fall back to the standard order resolution
            // via payments.razorpay_order_id.
            orderId = resolveOrderId(root);
        }
        if (orderId == null) {
            log.error("ALERT: refund.processed webhook matches no local payment row "
                    + "(razorpay payment id '{}', refund id '{}') — acknowledged; "
                    + "manual review required", razorpayPaymentId, refundId);
            return;
        }

        // Razorpay reports the refunded amount in paise; payments store rupees.
        BigDecimal amount = refund.hasNonNull("amount")
                ? BigDecimal.valueOf(refund.path("amount").asLong()).movePointLeft(2)
                : null;
        paymentService.markRefunded(orderId, new RefundInfo(refundId, amount, root));
    }

    // ------------------------------------------------------------------
    // Payload helpers
    // ------------------------------------------------------------------

    private JsonNode parse(String rawBody) {
        try {
            return objectMapper.readTree(rawBody);
        } catch (Exception e) {
            // Authentic (signed) but unparseable payload — fail the transaction
            // so nothing commits and Razorpay retries (5xx via the generic handler).
            throw new IllegalStateException("unparseable webhook payload", e);
        }
    }

    /**
     * Event id used as the idempotency key: the {@code X-Razorpay-Event-Id}
     * header when present, else the payload's top-level {@code id}, else a
     * deterministic id derived from the event type and entity id (same retry
     * → same key), else a SHA-256 of the raw body as the last resort.
     */
    private String resolveEventId(String headerEventId, JsonNode root, String eventType, String rawBody) {
        if (headerEventId != null && !headerEventId.isBlank()) {
            return headerEventId;
        }
        String payloadId = root.path("id").asText("");
        if (!payloadId.isBlank()) {
            return payloadId;
        }
        String entityId = entity(root, "payment").path("id").asText("");
        if (entityId.isBlank()) {
            entityId = entity(root, "refund").path("id").asText("");
        }
        if (!entityId.isBlank()) {
            return eventType + ":" + entityId;
        }
        return "sha256:" + sha256Hex(rawBody);
    }

    /**
     * Resolves the local order id from the webhook's payment entity:
     * {@code payload.payment.entity.order_id} (the Razorpay order id) is looked
     * up against {@code payments.razorpay_order_id}. Returns {@code null} when
     * no matching payment row exists (stubs only log; task 7.2+ decide policy).
     */
    private Long resolveOrderId(JsonNode root) {
        String razorpayOrderId = entity(root, "payment").path("order_id").asText("");
        if (razorpayOrderId.isBlank()) {
            return null;
        }
        return paymentRepository.findByRazorpayOrderId(razorpayOrderId)
                .map(Payment::getOrderId)
                .orElse(null);
    }

    /**
     * Refund-specific order resolution: refund webhooks carry the refund
     * entity (with {@code payment_id}) rather than a payment entity with an
     * {@code order_id}, so the lookup goes against
     * {@code payments.razorpay_payment_id} first, falling back to the
     * refund id recorded at initiation ({@code payments.razorpay_refund_id}).
     * Returns {@code null} when no matching payment row exists.
     */
    private Long resolveOrderIdForRefund(String razorpayPaymentId, String refundId) {
        if (razorpayPaymentId != null) {
            Long orderId = paymentRepository.findByRazorpayPaymentId(razorpayPaymentId)
                    .map(Payment::getOrderId)
                    .orElse(null);
            if (orderId != null) {
                return orderId;
            }
        }
        if (refundId != null) {
            return paymentRepository.findByRazorpayRefundId(refundId)
                    .map(Payment::getOrderId)
                    .orElse(null);
        }
        return null;
    }

    /** Razorpay wraps entities as {@code payload.<name>.entity}. */
    private static JsonNode entity(JsonNode root, String name) {
        return root.path("payload").path(name).path("entity");
    }

    /** Non-blank text of {@code node.field}, or null when absent/blank. */
    private static String textOrNull(JsonNode node, String field) {
        String value = node.path(field).asText("");
        return value.isBlank() ? null : value;
    }

    private static String sha256Hex(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable", e); // mandatory JCA algorithm
        }
    }
}
