package com.avnagems.api.payment;

import com.avnagems.api.common.ApiException;
import com.avnagems.api.coupon.CouponRepository;
import com.avnagems.api.coupon.CouponService;
import com.avnagems.api.notification.WhatsAppNotificationService;
import com.avnagems.api.order.GuestTokenUtil;
import com.avnagems.api.order.Order;
import com.avnagems.api.order.dto.GuestCheckoutDtos;
import com.avnagems.api.payment.dto.CapturedPayment;
import com.avnagems.api.payment.dto.PaymentInitResponse;
import com.avnagems.api.payment.dto.RefundInfo;
import com.avnagems.api.payment.dto.VerifyRequest;
import com.avnagems.api.payment.dto.VerifyResult;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Payment lifecycle orchestration over the Razorpay boundary.
 *
 * <p>This class owns the {@code payments} table, payment initiation,
 * client-side verification, and the SHARED confirmation core
 * ({@link #confirmPaid} / {@link #markFailed}, LLD-3) invoked by BOTH the
 * webhook handler and the reconciliation polling job — there is exactly one
 * PENDING_PAYMENT→PAID code path in the system. It also owns refund
 * initiation ({@link #refund}) and the SHARED idempotent refund recording
 * ({@link #markRefunded}) invoked by BOTH the {@code refund.processed}
 * webhook handler and the pending-refund reconciliation poll.</p>
 */
@Service
public class PaymentService {

    private static final Logger log = LoggerFactory.getLogger(PaymentService.class);

    private static final String ORDER_NOT_FOUND = "ORDER_NOT_FOUND";
    private static final String PAYMENT_SIGNATURE_INVALID = "PAYMENT_SIGNATURE_INVALID";
    private static final String PAYMENT_NOT_RETRYABLE = "PAYMENT_NOT_RETRYABLE";
    private static final String REFUND_NOT_ALLOWED = "REFUND_NOT_ALLOWED";
    private static final String PARTIAL_REFUND_NOT_SUPPORTED = "PARTIAL_REFUND_NOT_SUPPORTED";

    private final RazorpayClient razorpayClient;
    private final PaymentRepository paymentRepository;
    private final PaymentOrderRepository paymentOrderRepository;
    private final SignatureVerifier signatureVerifier;
    private final RazorpayProperties props;
    private final JdbcTemplate jdbc;
    private final CouponRepository couponRepository;
    private final CouponService couponService;
    private WhatsAppNotificationService whatsAppNotificationService;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setWhatsAppNotificationService(WhatsAppNotificationService whatsAppNotificationService) {
        this.whatsAppNotificationService = whatsAppNotificationService;
    }

    public PaymentService(RazorpayClient razorpayClient,
                          PaymentRepository paymentRepository,
                          PaymentOrderRepository paymentOrderRepository,
                          SignatureVerifier signatureVerifier,
                          RazorpayProperties props,
                          JdbcTemplate jdbc,
                          CouponRepository couponRepository,
                          CouponService couponService) {
        this.razorpayClient = razorpayClient;
        this.paymentRepository = paymentRepository;
        this.paymentOrderRepository = paymentOrderRepository;
        this.signatureVerifier = signatureVerifier;
        this.props = props;
        this.jdbc = jdbc;
        this.couponRepository = couponRepository;
        this.couponService = couponService;
    }

    /**
     * Initiates online payment for a PENDING_PAYMENT order: creates the
     * Razorpay order for the order total in paise ({@code total × 100}),
     * persists exactly one {@code payments} row with status
     * {@link PaymentStatus#CREATED} linked to the Razorpay order id, and
     * returns the fields the client needs to open the Razorpay checkout —
     * including only the <b>public</b> key id.
     *
     * <p>On Razorpay API failure after the client's retries,
     * {@code PAYMENT_INIT_FAILED} (502) propagates from
     * {@link RazorpayClient#createOrder} with no {@code payments} row
     * written. The caller must ensure the local PENDING_PAYMENT order is
     * retained (persisted independently of this call) so the customer can
     * re-initiate payment.</p>
     *
     * @param order a persisted PENDING_PAYMENT order (id and total assigned)
     */
    @Transactional
    public PaymentInitResponse initForOrder(Order order) {
        // NUMERIC(10,2) rupees → paise; scale-2 total makes this exact.
        long amountPaise = order.getTotal().movePointRight(2).longValueExact();
        String currency = "INR";

        // Retry + PAYMENT_INIT_FAILED (502) on exhaustion are handled inside
        // the client; the exception propagates before any payments row exists.
        RazorpayOrder razorpayOrder =
                razorpayClient.createOrder(amountPaise, String.valueOf(order.getId()), currency);

        Payment payment = new Payment();
        payment.setOrderId(order.getId());
        payment.setRazorpayOrderId(razorpayOrder.id());
        payment.setAmount(order.getTotal());
        payment.setCurrency(currency);
        payment.setStatus(PaymentStatus.CREATED);
        paymentRepository.save(payment);

        return new PaymentInitResponse(
                order.getId(), razorpayOrder.id(), props.getKeyId(), amountPaise, currency);
    }

    /**
     * Returns the existing Razorpay checkout init fields for a PENDING_PAYMENT
     * order owned by {@code userId}, allowing the customer to resume/retry
     * payment from the order detail page without creating a duplicate order.
     */
    @Transactional(readOnly = true)
    public PaymentInitResponse getPaymentInitForOrder(Long userId, Long orderId) {
        PaymentOrderRepository.OrderStatusView order =
                paymentOrderRepository.findByIdAndUserId(orderId, userId)
                        .orElseThrow(() -> new ApiException(
                                HttpStatus.NOT_FOUND, ORDER_NOT_FOUND, "Order not found"));
        if (!"PENDING_PAYMENT".equals(order.getStatus().name())) {
            throw new ApiException(HttpStatus.CONFLICT, PAYMENT_NOT_RETRYABLE,
                    "This order is no longer awaiting payment.");
        }
        Payment payment = paymentRepository.findByOrderId(orderId)
                .filter(p -> p.getStatus() == PaymentStatus.CREATED
                        || p.getStatus() == PaymentStatus.SIGNATURE_VERIFIED)
                .orElseThrow(() -> new ApiException(HttpStatus.CONFLICT, PAYMENT_NOT_RETRYABLE,
                        "No pending payment is available to retry for this order."));
        long amountPaise = payment.getAmount().movePointRight(2).longValueExact();
        return new PaymentInitResponse(
                orderId, payment.getRazorpayOrderId(), props.getKeyId(), amountPaise, payment.getCurrency());
    }

    /** Returns Razorpay checkout init fields for a guest's PENDING_PAYMENT order. */
    @Transactional(readOnly = true)
    public PaymentInitResponse getGuestPaymentInit(Long orderId, String guestToken) {
        verifyGuestOrderToken(orderId, guestToken);
        String status = currentStatus(orderId);
        if (!"PENDING_PAYMENT".equals(status)) {
            throw new ApiException(HttpStatus.CONFLICT, PAYMENT_NOT_RETRYABLE,
                    "This order is no longer awaiting payment.");
        }
        Payment payment = paymentRepository.findByOrderId(orderId)
                .filter(p -> p.getStatus() == PaymentStatus.CREATED
                        || p.getStatus() == PaymentStatus.SIGNATURE_VERIFIED)
                .orElseThrow(() -> new ApiException(HttpStatus.CONFLICT, PAYMENT_NOT_RETRYABLE,
                        "No pending payment is available to retry for this order."));
        long amountPaise = payment.getAmount().movePointRight(2).longValueExact();
        return new PaymentInitResponse(
                orderId, payment.getRazorpayOrderId(), props.getKeyId(), amountPaise, payment.getCurrency());
    }

    /** Provisional payment verification for a guest order using its constant-time token. */
    @Transactional
    public VerifyResult verifyGuest(GuestCheckoutDtos.VerifyPaymentRequest req) {
        verifyGuestOrderToken(req.orderId(), req.guestToken());
        Payment payment = paymentRepository.findByRazorpayOrderId(req.razorpayOrderId())
                .filter(p -> p.getOrderId().equals(req.orderId()))
                .orElseThrow(() -> new ApiException(
                        HttpStatus.NOT_FOUND, ORDER_NOT_FOUND, "Order not found"));

        boolean valid = signatureVerifier.verifyPaymentSignature(
                req.razorpayOrderId(), req.razorpayPaymentId(), req.razorpaySignature());
        if (!valid) {
            throw new ApiException(HttpStatus.BAD_REQUEST,
                    PAYMENT_SIGNATURE_INVALID, "Payment signature verification failed");
        }

        if (payment.getStatus() == PaymentStatus.CREATED
                || payment.getStatus() == PaymentStatus.SIGNATURE_VERIFIED) {
            payment.setRazorpayPaymentId(req.razorpayPaymentId());
            payment.setStatus(PaymentStatus.SIGNATURE_VERIFIED);
            payment.setUpdatedAt(Instant.now());
            paymentRepository.save(payment);
        }

        return new VerifyResult(currentStatus(req.orderId()));
    }

    private void verifyGuestOrderToken(Long orderId, String guestToken) {
        List<String> hashes = jdbc.queryForList(
                "SELECT guest_token_hash FROM orders WHERE id = ? AND user_id IS NULL",
                String.class, orderId);
        if (hashes.isEmpty() || !GuestTokenUtil.matches(guestToken, hashes.get(0))) {
            throw new ApiException(HttpStatus.NOT_FOUND, ORDER_NOT_FOUND, "Order not found");
        }
    }

    /**
     * Client-side payment verification ({@code POST /api/payments/verify}).
     *
     * <p>Verifies the browser-callback HMAC via
     * {@link SignatureVerifier#verifyPaymentSignature} (constant-time inside);
     * on success records the {@code razorpay_payment_id} and marks the payment
     * {@link PaymentStatus#SIGNATURE_VERIFIED} as a <b>provisional</b> state,
     * returning the order's current status. Verification alone never
     * transitions the order to PAID — the webhook / reconciliation poll
     * remains the source of truth, so a payment already {@code CAPTURED}
     * (webhook won the race) is left untouched.</p>
     *
     * @throws ApiException {@code ORDER_NOT_FOUND} (404) for an unknown
     *         Razorpay order id or an order not owned by {@code userId};
     *         {@code PAYMENT_SIGNATURE_INVALID} (400) on HMAC mismatch, with
     *         the payment row unchanged and the order left unconfirmed
     */
    @Transactional
    public VerifyResult verify(Long userId, VerifyRequest req) {
        Payment payment = paymentRepository.findByRazorpayOrderId(req.razorpayOrderId())
                .orElseThrow(() -> new ApiException(
                        HttpStatus.NOT_FOUND, ORDER_NOT_FOUND, "Order not found"));

        // Ownership: cross-user access is indistinguishable from not-found.
        PaymentOrderRepository.OrderStatusView order =
                paymentOrderRepository.findByIdAndUserId(payment.getOrderId(), userId)
                        .orElseThrow(() -> new ApiException(
                                HttpStatus.NOT_FOUND, ORDER_NOT_FOUND, "Order not found"));

        boolean valid = signatureVerifier.verifyPaymentSignature(
                req.razorpayOrderId(), req.razorpayPaymentId(), req.razorpaySignature());
        if (!valid) {
            // No state change: the Razorpay-side status (webhook or
            // reconciliation poll) remains the source of truth.
            throw new ApiException(HttpStatus.BAD_REQUEST,
                    PAYMENT_SIGNATURE_INVALID, "Payment signature verification failed");
        }

        // Provisional mark only from pre-confirmation states; never downgrade
        // a CAPTURED/FAILED/REFUND* payment recorded by the webhook or poll.
        if (payment.getStatus() == PaymentStatus.CREATED
                || payment.getStatus() == PaymentStatus.SIGNATURE_VERIFIED) {
            payment.setRazorpayPaymentId(req.razorpayPaymentId());
            payment.setStatus(PaymentStatus.SIGNATURE_VERIFIED);
            payment.setUpdatedAt(Instant.now());
            paymentRepository.save(payment);
        }

        return new VerifyResult(order.getStatus().name());
    }

    // ------------------------------------------------------------------
    // SHARED confirmation core (LLD-3) — the single PENDING_PAYMENT→PAID
    // code path, invoked by BOTH the webhook handler (WebhookService) and
    // the reconciliation polling job (task 7.10). Status-guarded UPDATEs
    // give first-writer-wins semantics across all interleavings.
    // ------------------------------------------------------------------

    /**
     * Confirms an ONLINE order as PAID with exactly-once side effects
     * (Requirements 1.2, 1.3, 1.17, 1.23, 3.2, 3.15).
     *
     * <ol>
     *   <li><b>Guarded status transition</b> — {@code PENDING_PAYMENT}
     *       → {@code PAID}, setting {@code paid_at}; the ONLY legal path to
     *       PAID (the state machine defines no PAYMENT_FAILED→PAID edge).
     *       Zero rows updated means another path won first (already PAID) or
     *       the order left PENDING_PAYMENT — an EXPIRED or PAYMENT_FAILED
     *       order with a captured payment is logged for manual reconciliation
     *       and never auto-confirmed (Requirement 1.18); either way this call
     *       no-ops.</li>
     *   <li><b>Exactly-once gate</b> — flip {@code stock_decremented}
     *       false→true in a guarded UPDATE; only when that flip affects a row
     *       do the per-line stock decrements, coupon redemption, and the
     *       confirmation notification run — exactly once per order regardless
     *       of duplicate webhooks, retries, or webhook/poll races.</li>
     *   <li><b>Stock guard</b> — each line decrement carries
     *       {@code WHERE stock_qty >= ?} so stock never goes negative; a
     *       zero-row line decrement is flagged for manual admin review
     *       (log-and-alert — the forward-only schema has no fitting column)
     *       and processing continues, never failing the confirmation.</li>
     *   <li><b>Coupon</b> — redeemed quietly (never fails the confirmation;
     *       the customer already paid the discounted total locked at
     *       placement); a zero-row redemption is flagged for admin review.</li>
     *   <li><b>Payment record</b> — marked {@link PaymentStatus#CAPTURED}
     *       with the Razorpay payment id, method, and raw payload.</li>
     * </ol>
     *
     * <p>Joins the caller's transaction (webhook: the handler's single
     * transaction; poll: one transaction per candidate).</p>
     */
    @Transactional
    public void confirmPaid(Long orderId, CapturedPayment payment) {
        // a. Guarded status transition — first-writer-wins between
        //    verify/webhook/webhook-retry/reconciliation-poll.
        int updated = jdbc.update("""
                UPDATE orders SET status = 'PAID', paid_at = now()
                WHERE id = ? AND status = 'PENDING_PAYMENT'""", orderId);
        if (updated == 0) {
            logZeroRowConfirmation(orderId);
            return;
        }

        // b. EXACTLY-ONCE gate: the flag flip is atomic with this transaction,
        //    so the side effects below run at most once per order ever.
        int flag = jdbc.update("""
                UPDATE orders SET stock_decremented = TRUE
                WHERE id = ? AND stock_decremented = FALSE""", orderId);
        if (flag == 1) {
            decrementStockOnce(orderId);
            redeemCouponIfPresent(orderId);
            clearCartIfRequested(orderId);
            // Confirmation notification exactly once, inside the flag-gated
            // block. No notification infrastructure exists yet — the log line
            // is the enqueue point future tasks replace with a real channel.
            log.info("order confirmation notification enqueued for order {}", orderId);
            if (whatsAppNotificationService != null) {
                whatsAppNotificationService.sendOrderConfirmation(orderId);
            }
        }

        // c. Record the capture on the payments row (status, id, method, payload).
        markCaptured(orderId, payment);
    }

    /**
     * Guarded {@code PENDING_PAYMENT → PAYMENT_FAILED} transition — shared by
     * the webhook {@code payment.failed} path and the reconciliation poll's
     * all-attempts-failed outcome (Requirements 1.13, 1.24). A zero-row match
     * (order already PAID, EXPIRED, or FAILED) is a logged no-op that leaves
     * the payment row untouched.
     *
     * <p>When the order transition succeeds, the order's payment row is also
     * marked {@link PaymentStatus#FAILED} — but only from the pre-confirmation
     * states {@code CREATED}/{@code SIGNATURE_VERIFIED}, never downgrading a
     * {@code CAPTURED}/{@code REFUND*} payment. PAYMENT_FAILED is terminal for
     * automated confirmation: a capture observed later for a PAYMENT_FAILED
     * order is alert-logged by {@link #confirmPaid} for manual reconciliation,
     * never auto-confirmed (there is no PAYMENT_FAILED→PAID edge in the state
     * machine).</p>
     */
    @Transactional
    public void markFailed(Long orderId) {
        int updated = jdbc.update("""
                UPDATE orders SET status = 'PAYMENT_FAILED'
                WHERE id = ? AND status = 'PENDING_PAYMENT'""", orderId);
        if (updated == 0) {
            log.info("markFailed no-op for order {} (status {}) — not PENDING_PAYMENT",
                    orderId, currentStatus(orderId));
            return;
        }
        // Keep the payments lifecycle in step with the order: CREATED or
        // SIGNATURE_VERIFIED → FAILED (the guard mirrors verify()'s
        // never-downgrade rule for CAPTURED/REFUND* rows).
        paymentRepository.findByOrderId(orderId).ifPresentOrElse(p -> {
            if (p.getStatus() == PaymentStatus.CREATED
                    || p.getStatus() == PaymentStatus.SIGNATURE_VERIFIED) {
                p.setStatus(PaymentStatus.FAILED);
                p.setUpdatedAt(Instant.now());
                paymentRepository.save(p);
            }
        }, () -> log.warn("no payments row found for order {} while marking failure", orderId));
    }

    // ------------------------------------------------------------------
    // Refund flow — initiation (admin-triggered, exposed via task 11.2's
    // endpoint) and the SHARED idempotent refund recording invoked by BOTH
    // the refund.processed webhook handler and the pending-refund
    // reconciliation poll (task 7.10).
    // ------------------------------------------------------------------

    /**
     * Initiates an admin refund (Requirement 1.14): allowed only for an
     * order in PAID or DELIVERED status whose payment is
     * {@link PaymentStatus#CAPTURED} with a recorded Razorpay payment id.
     * v1 supports FULL refunds only — a supplied {@code amount} that does not
     * equal the full captured amount is rejected before any Razorpay call.
     *
     * <p><b>Atomic status claim (first-writer-wins, Requirement 1.21)</b> — a
     * guarded {@code UPDATE payments SET status='REFUND_PENDING' WHERE id=? AND
     * status='CAPTURED'} runs BEFORE {@link RazorpayClient#createRefund}. Only a
     * one-row match proceeds to the Razorpay call; two concurrent refunds
     * serialize on the row lock and the loser matches zero rows, so
     * {@code createRefund} fires at most once per capture. The refund
     * <b>intent</b> is then recorded on the payment row — status
     * {@link PaymentStatus#REFUND_PENDING}, the Razorpay refund id, and the full
     * refund amount. The caller (admin endpoint) responds HTTP 202; the order
     * transitions to REFUNDED only when the {@code refund.processed} webhook or
     * the reconciliation poll reports it ({@link #markRefunded}).</p>
     *
     * @param orderId the local order id
     * @param amount  the refund amount in rupees, or null for a full refund;
     *                when non-null it must equal the full captured amount
     * @param reason  optional free-text reason, logged for the audit trail
     * @throws ApiException {@code REFUND_NOT_ALLOWED} (409) when the order is not
     *         PAID/DELIVERED, has no captured payment, or a concurrent refund
     *         already claimed the capture; {@code PARTIAL_REFUND_NOT_SUPPORTED}
     *         (422) when a partial amount is requested; {@code REFUND_INIT_FAILED}
     *         (502) propagates from the client on exhausted retries — in every
     *         case before {@code createRefund} runs
     */
    @Transactional
    public void refund(Long orderId, BigDecimal amount, String reason) {
        String orderStatus = currentStatus(orderId);
        if (!"PAID".equals(orderStatus) && !"DELIVERED".equals(orderStatus)) {
            throw new ApiException(HttpStatus.CONFLICT, REFUND_NOT_ALLOWED,
                    "Refund is only allowed for orders in PAID or DELIVERED status");
        }

        Payment payment = paymentRepository.findByOrderId(orderId)
                .filter(p -> p.getStatus() == PaymentStatus.CAPTURED
                        && p.getRazorpayPaymentId() != null
                        && !p.getRazorpayPaymentId().isBlank())
                .orElseThrow(() -> new ApiException(HttpStatus.CONFLICT, REFUND_NOT_ALLOWED,
                        "Order has no captured payment to refund"));

        // v1: full refunds only. A supplied amount must equal the full captured amount.
        BigDecimal refundable = payment.getAmount();
        if (amount != null && amount.compareTo(refundable) != 0) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, PARTIAL_REFUND_NOT_SUPPORTED,
                    "Partial refunds are not supported; the full captured amount is refunded");
        }

        // Atomic status claim BEFORE Razorpay: only a one-row match proceeds, so
        // two concurrent refunds cannot both reach createRefund (first-writer-wins).
        int claimed = jdbc.update("""
                UPDATE payments SET status = 'REFUND_PENDING'
                WHERE id = ? AND status = 'CAPTURED'""", payment.getId());
        if (claimed == 0) {
            throw new ApiException(HttpStatus.CONFLICT, REFUND_NOT_ALLOWED,
                    "A refund is already in progress for this payment");
        }

        // Retry + REFUND_INIT_FAILED (502) on exhaustion happen inside the
        // client; the exception propagates (and rolls back the claim) before any
        // further row changes. null = full refund of the captured amount.
        RazorpayRefund refund =
                razorpayClient.createRefund(payment.getRazorpayPaymentId(), null);

        // Record the refund INTENT: pending until the webhook/poll confirms.
        payment.setStatus(PaymentStatus.REFUND_PENDING);
        payment.setRazorpayRefundId(refund.id());
        payment.setRefundAmount(refundable);
        payment.setUpdatedAt(Instant.now());
        paymentRepository.save(payment);

        log.info("full refund {} initiated for order {} (amount {}, reason: {})",
                refund.id(), orderId, refundable, reason);
    }

    /**
     * Idempotent, status-guarded {@code PAID/DELIVERED → REFUNDED}
     * transition plus refund recording (Requirement 1.15) — the SHARED
     * refund core invoked by BOTH the {@code refund.processed} webhook
     * handler and the pending-refund reconciliation poll, mirroring
     * {@link #confirmPaid} for the confirmation side.
     *
     * <p>The guarded UPDATE sets {@code refunded_at} and matches only
     * PAID/DELIVERED (the states a pending refund legitimately sits in —
     * refund-pending is a <i>payment</i> status, the order stays
     * PAID/DELIVERED until processed). A zero-row match (duplicate webhook,
     * webhook/poll race loser, or already REFUNDED) is a logged no-op that
     * leaves the payment row untouched — first-writer-wins.</p>
     *
     * <p>When the transition wins, the payment row is marked
     * {@link PaymentStatus#REFUNDED} with the refund id, amount, and raw
     * payload from whichever source observed the processed refund.</p>
     */
    @Transactional
    public void markRefunded(Long orderId, RefundInfo refund) {
        int updated = jdbc.update("""
                UPDATE orders SET status = 'REFUNDED', refunded_at = now()
                WHERE id = ? AND status IN ('PAID', 'DELIVERED')""", orderId);
        if (updated == 0) {
            log.info("markRefunded no-op for order {} (status {}) — already REFUNDED "
                    + "or not in a refundable state", orderId, currentStatus(orderId));
            return;
        }

        paymentRepository.findByOrderId(orderId).ifPresentOrElse(p -> {
            p.setStatus(PaymentStatus.REFUNDED);
            if (refund.razorpayRefundId() != null && !refund.razorpayRefundId().isBlank()) {
                p.setRazorpayRefundId(refund.razorpayRefundId());
            }
            if (refund.amount() != null) {
                p.setRefundAmount(refund.amount());
            }
            if (refund.rawPayload() != null) {
                p.setRawPayload(refund.rawPayload());
            }
            p.setUpdatedAt(Instant.now());
            paymentRepository.save(p);
        }, () -> log.warn("no payments row found for order {} while marking refund", orderId));
    }

    /**
     * Distinguishes why the guarded PAID transition matched zero rows: an
     * EXPIRED or PAYMENT_FAILED order gets an error-level alert for manual
     * reconciliation (Requirement 1.18 — never auto-confirmed; neither state
     * has a legal edge to PAID); anything else is a benign already-confirmed
     * duplicate (webhook retry or webhook/poll race loser).
     */
    private void logZeroRowConfirmation(Long orderId) {
        String status = currentStatus(orderId);
        if ("EXPIRED".equals(status) || "PAYMENT_FAILED".equals(status)) {
            log.error("ALERT: payment confirmation arrived for order {} already {} — "
                    + "not transitioned to PAID; manual reconciliation required (refund via "
                    + "Razorpay dashboard or admin)", orderId, status);
        } else {
            log.info("confirmPaid no-op for order {} (status {}) — already confirmed "
                    + "or in a terminal state", orderId, status);
        }
    }

    /**
     * Per-line stock decrements with the row-level guard
     * {@code WHERE stock_qty >= ?} so {@code stock_qty} never goes negative.
     * A zero-row decrement (oversell crossing) flags the order for manual
     * admin review via an error-level alert — the schema is forward-only with
     * no fitting order column for a persisted indicator — and processing
     * continues so the confirmation still succeeds (Requirement 1.3).
     */
    private void decrementStockOnce(Long orderId) {
        List<OrderLine> lines = jdbc.query(
                "SELECT variant_id, qty FROM order_items WHERE order_id = ?",
                (rs, i) -> new OrderLine(rs.getLong("variant_id"), rs.getInt("qty")),
                orderId);
        for (OrderLine line : lines) {
            int rows = jdbc.update("""
                    UPDATE product_variants SET stock_qty = stock_qty - ?
                    WHERE id = ? AND stock_qty >= ?""",
                    line.qty(), line.variantId(), line.qty());
            if (rows == 0) {
                String reason = "Stock decrement for variant " + line.variantId() + " (qty "
                        + line.qty() + ") would go negative and was skipped; reconcile "
                        + "inventory and fulfilment manually";
                log.error("ALERT: order {} NEEDS MANUAL REVIEW — {}", orderId, reason);
                flagManualReview(orderId, reason);
            }
        }
    }

    /**
     * Redeems the order's coupon exactly once inside the confirmation
     * transaction (the caller's flag-gated block guarantees at-most-once).
     * Uses a direct {@code coupon_id} lookup to stay on the same JDBC path
     * as the rest of the confirmation core. A zero-row redemption (exhausted/deactivated
     * since placement) never fails the confirmation; the order is flagged for
     * admin review (Requirements 3.2, 3.15).
     */
    private void redeemCouponIfPresent(Long orderId) {
        List<Long> couponIds = jdbc.queryForList(
                "SELECT coupon_id FROM orders WHERE id = ? AND coupon_id IS NOT NULL",
                Long.class, orderId);
        if (couponIds.isEmpty()) {
            return;
        }
        Long couponId = couponIds.get(0);
        couponRepository.findById(couponId).ifPresentOrElse(coupon -> {
            if (!couponService.redeemQuietly(coupon)) {
                String reason = "Coupon " + couponId + " could not be redeemed at the PAID "
                        + "transition (exhausted or deactivated); the customer already paid "
                        + "the discounted total";
                log.error("ALERT: order {} NEEDS MANUAL REVIEW — {}", orderId, reason);
                flagManualReview(orderId, reason);
            }
        }, () -> {
            String reason = "References coupon " + couponId + " which no longer exists";
            log.error("ALERT: order {} NEEDS MANUAL REVIEW — {}", orderId, reason);
            flagManualReview(orderId, reason);
        });
    }

    /**
     * Clears the customer's cart after an ONLINE cart-checkout order is
     * confirmed PAID (never for buy-now orders, which have
     * {@code clear_cart_on_paid = FALSE}).
     */
    private void clearCartIfRequested(Long orderId) {
        List<Long> userIds = jdbc.queryForList(
                "SELECT user_id FROM orders WHERE id = ? AND clear_cart_on_paid = TRUE",
                Long.class, orderId);
        if (userIds.isEmpty()) {
            return;
        }
        jdbc.update("""
                DELETE FROM cart_items
                WHERE cart_id IN (SELECT id FROM carts WHERE user_id = ?)""",
                userIds.get(0));
    }

    /**
     * Persists the needs-manual-review indicator on the order via a guarded
     * UPDATE (Requirement 1.3): the first reason to arrive wins
     * ({@code WHERE needs_manual_review = FALSE}), so a later flag never
     * overwrites the earliest recorded cause and the existing confirmation flow
     * (already-set status, stock, and payment rows) is left untouched.
     */
    private void flagManualReview(Long orderId, String reason) {
        jdbc.update("""
                UPDATE orders SET needs_manual_review = TRUE, needs_manual_review_reason = ?
                WHERE id = ? AND needs_manual_review = FALSE""", reason, orderId);
    }

    /**
     * Marks the order's payment row {@link PaymentStatus#CAPTURED}, recording
     * the Razorpay payment id, method, and raw payload from whichever source
     * (webhook event or status-fetch response) observed the capture.
     */
    private void markCaptured(Long orderId, CapturedPayment captured) {
        paymentRepository.findByOrderId(orderId).ifPresentOrElse(p -> {
            p.setStatus(PaymentStatus.CAPTURED);
            if (captured.razorpayPaymentId() != null && !captured.razorpayPaymentId().isBlank()) {
                p.setRazorpayPaymentId(captured.razorpayPaymentId());
            }
            if (captured.method() != null && !captured.method().isBlank()) {
                p.setMethod(captured.method());
            }
            if (captured.rawPayload() != null) {
                p.setRawPayload(captured.rawPayload());
            }
            p.setUpdatedAt(Instant.now());
            paymentRepository.save(p);
        }, () -> log.warn("no payments row found for order {} while marking capture", orderId));
    }

    private String currentStatus(Long orderId) {
        List<String> rows = jdbc.queryForList(
                "SELECT status FROM orders WHERE id = ?", String.class, orderId);
        return rows.isEmpty() ? "UNKNOWN" : rows.get(0);
    }

    /** One order line's stock movement: {@code (variant_id, qty)}. */
    record OrderLine(long variantId, int qty) {
    }
}
