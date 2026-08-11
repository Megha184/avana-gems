package com.avnagems.api.payment;

import java.util.List;

/**
 * Razorpay REST wrapper — the ONLY class that talks to Razorpay. Key id and
 * secret are injected from config ({@link RazorpayProperties}) and never
 * exposed to clients. Covers all three API surfaces: order/refund creation,
 * status-fetch (reconciliation polling), and — indirectly — the webhook
 * events these APIs mirror.
 *
 * <p>Defined as an interface so integration tests can mock the Razorpay
 * boundary with a single {@code @MockitoBean}.</p>
 *
 * <p><b>Retry contract</b> (implemented by {@link RestRazorpayClient}):
 * creation calls retry with exponential backoff (3 attempts, initial delay
 * 1s, doubling); status-fetch calls do NOT retry — a failed fetch propagates
 * so the reconciliation job can log it and retry on the next scan cycle.</p>
 */
public interface RazorpayClient {

    /**
     * Creates a Razorpay order via {@code POST /orders}.
     *
     * <p>Retries with exponential backoff; exhausted retries surface
     * {@code PAYMENT_INIT_FAILED} (HTTP 502) — the local PENDING_PAYMENT
     * order is retained by the caller so the customer can re-initiate.</p>
     */
    RazorpayOrder createOrder(long amountPaise, String receipt, String currency);

    /**
     * Creates a refund via {@code POST /payments/{paymentId}/refund}.
     *
     * @param amountPaise partial refund amount in paise, or {@code null} for
     *                    a full refund
     *                    <p>Retries with exponential backoff; exhausted
     *                    retries surface {@code REFUND_INIT_FAILED} (HTTP 502).</p>
     */
    RazorpayRefund createRefund(String razorpayPaymentId, Long amountPaise);

    /**
     * Fetches all payments attempted against a Razorpay order via
     * {@code GET /orders/{id}/payments}. Used by the reconciliation poll.
     *
     * <p>No retry within a cycle: failures propagate to the caller, which
     * logs and retries on the next scan cycle.</p>
     */
    List<RazorpayPayment> fetchPaymentsForOrder(String razorpayOrderId);

    /**
     * Fetches a refund's current status via {@code GET /refunds/{id}}.
     * Used by the pending-refund reconciliation poll.
     *
     * <p>No retry within a cycle: failures propagate to the caller, which
     * logs and retries on the next scan cycle.</p>
     */
    RazorpayRefund fetchRefund(String razorpayRefundId);
}
