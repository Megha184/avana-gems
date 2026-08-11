package com.avnagems.api.payment;

import com.avnagems.api.payment.dto.CapturedPayment;
import com.avnagems.api.payment.dto.RefundInfo;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Payment reconciliation polling job (design LLD-8) — the fallback
 * confirmation path when webhooks are delayed, unregistered, or lost.
 *
 * <p>The job never contains its own transition logic: it resolves the truth
 * from Razorpay's status-fetch APIs ({@link RazorpayClient#fetchPaymentsForOrder}
 * / {@link RazorpayClient#fetchRefund}) and delegates to the same guarded,
 * shared cores the webhook handler uses — {@link PaymentService#confirmPaid},
 * {@link PaymentService#markFailed}, {@link PaymentService#markRefunded}.
 * First-writer-wins between the webhook and the poll falls out of the
 * status-guarded UPDATEs inside those methods; a poll observing a capture
 * for an order the expiry job already moved to EXPIRED is a logged no-op
 * requiring manual reconciliation (Requirement 1.18).</p>
 *
 * <p>The scheduled methods are deliberately NOT transactional: each shared
 * core method is {@code @Transactional}, so every candidate is processed in
 * its own transaction — one failing candidate never blocks or rolls back the
 * rest of the batch.</p>
 *
 * <p>Requirements 1.18, 1.22–1.26.</p>
 */
@Component
public class PaymentReconciliationJob {

    private static final Logger log = LoggerFactory.getLogger(PaymentReconciliationJob.class);

    /**
     * Reconcilable candidates: PENDING_PAYMENT orders whose payment row is
     * still CREATED or SIGNATURE_VERIFIED, older than the reconcile minimum
     * age (webhook head start), and not yet past the pending TTL — candidates
     * beyond the TTL are the expiry job's business (LLD-7 bounds the window).
     */
    private static final String SQL_RECONCILABLE = """
            SELECT o.id AS order_id, p.razorpay_order_id
            FROM orders o
            JOIN payments p ON p.order_id = o.id
            WHERE o.status = 'PENDING_PAYMENT'
              AND p.status IN ('CREATED', 'SIGNATURE_VERIFIED')
              AND o.created_at < now() - make_interval(secs => ?)
              AND o.created_at >= now() - make_interval(mins => ?)
            ORDER BY o.created_at""";

    private final JdbcTemplate jdbc;
    private final PaymentRepository paymentRepository;
    private final RazorpayClient razorpayClient;
    private final PaymentService paymentService;
    private final RazorpayProperties props;
    private final ObjectMapper objectMapper;

    public PaymentReconciliationJob(JdbcTemplate jdbc,
                                    PaymentRepository paymentRepository,
                                    RazorpayClient razorpayClient,
                                    PaymentService paymentService,
                                    RazorpayProperties props,
                                    ObjectMapper objectMapper) {
        this.jdbc = jdbc;
        this.paymentRepository = paymentRepository;
        this.razorpayClient = razorpayClient;
        this.paymentService = paymentService;
        this.props = props;
        this.objectMapper = objectMapper;
    }

    /** A pending order awaiting reconciliation: local id + Razorpay order id. */
    record PendingCandidate(Long orderId, String razorpayOrderId) {
    }

    /**
     * Polls Razorpay for every reconcilable PENDING_PAYMENT order
     * (Requirement 1.22) and converges each on the shared confirmation cores:
     * a captured payment → {@link PaymentService#confirmPaid} (Requirement
     * 1.23); a non-empty list where every attempt failed →
     * {@link PaymentService#markFailed} (Requirement 1.24); anything else
     * (no attempt yet / still authorized) is a no-op retried next cycle.
     *
     * <p>A status-fetch failure is caught per candidate, logged, and the loop
     * continues — no order or payment rows change and no error surfaces to
     * any client; the candidate retries next cycle (Requirement 1.26).</p>
     */
    @Scheduled(fixedDelayString = "${avna.payment.reconcile-scan-ms:120000}")
    public void reconcilePendingPayments() {
        List<PendingCandidate> candidates = jdbc.query(SQL_RECONCILABLE,
                (rs, i) -> new PendingCandidate(
                        rs.getLong("order_id"), rs.getString("razorpay_order_id")),
                Math.toIntExact(props.getReconcileMinAgeSec()),      // default 90
                Math.toIntExact(props.getPendingTtlMin()));          // default 30

        for (PendingCandidate c : candidates) {   // each service call = own transaction
            List<RazorpayPayment> rps;
            try {
                rps = razorpayClient.fetchPaymentsForOrder(c.razorpayOrderId());
            } catch (Exception e) {
                // Transient — logged, nothing changed, next cycle retries (Req 1.26).
                log.warn("reconcile fetch failed for order {} (razorpay order {})",
                        c.orderId(), c.razorpayOrderId(), e);
                continue;
            }

            Optional<RazorpayPayment> captured = rps.stream()
                    .filter(p -> "captured".equals(p.status()))
                    .findFirst();

            if (captured.isPresent()) {
                RazorpayPayment rp = captured.get();
                // Same shared core as the webhook: guarded transition +
                // stock_decremented gate → first-writer-wins (Req 1.23); an
                // EXPIRED order no-ops with the alert log inside (Req 1.18).
                paymentService.confirmPaid(c.orderId(), new CapturedPayment(
                        rp.id(), rp.method(), objectMapper.valueToTree(rp)));
            } else if (!rps.isEmpty()
                    && rps.stream().allMatch(p -> "failed".equals(p.status()))) {
                paymentService.markFailed(c.orderId());   // guarded → PAYMENT_FAILED (Req 1.24)
            }
            // else: no attempt yet / still authorized — no-op, poll again next cycle.
        }
    }

    /**
     * Polls Razorpay for every payment stuck in REFUND_PENDING with a
     * recorded refund id; a refund reported processed converges on the same
     * idempotent {@link PaymentService#markRefunded} core the
     * {@code refund.processed} webhook uses (Requirement 1.25). Fetch
     * failures are logged per candidate and retried next cycle with nothing
     * changed (Requirement 1.26).
     */
    @Scheduled(fixedDelayString = "${avna.payment.reconcile-refund-scan-ms:300000}")
    public void reconcilePendingRefunds() {
        List<Payment> pending = paymentRepository
                .findByStatusAndRazorpayRefundIdIsNotNull(PaymentStatus.REFUND_PENDING);

        for (Payment p : pending) {               // each service call = own transaction
            RazorpayRefund refund;
            try {
                refund = razorpayClient.fetchRefund(p.getRazorpayRefundId());
            } catch (Exception e) {
                log.warn("reconcile refund fetch failed for order {} (refund {})",
                        p.getOrderId(), p.getRazorpayRefundId(), e);
                continue;                          // next cycle retries (Req 1.26)
            }

            if ("processed".equals(refund.status())) {
                // Paise → rupees; idempotent guarded transition inside (Req 1.25).
                paymentService.markRefunded(p.getOrderId(), new RefundInfo(
                        refund.id(),
                        BigDecimal.valueOf(refund.amount()).movePointLeft(2),
                        objectMapper.valueToTree(refund)));
            }
            // else: still pending/failed on Razorpay's side — retry next cycle.
        }
    }
}
