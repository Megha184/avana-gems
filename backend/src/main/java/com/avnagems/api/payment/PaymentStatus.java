package com.avnagems.api.payment;

/**
 * Lifecycle status of a {@link Payment} row, mirroring the CHECK-comment on
 * the {@code payments.status} column (V4 migration).
 *
 * <ul>
 *   <li>{@link #CREATED} — Razorpay order created, awaiting capture.</li>
 *   <li>{@link #SIGNATURE_VERIFIED} — client-side signature verified
 *       (provisional; webhook remains the source of truth).</li>
 *   <li>{@link #CAPTURED} — payment captured (order confirmed PAID).</li>
 *   <li>{@link #FAILED} — payment failed on the Razorpay side.</li>
 *   <li>{@link #REFUND_PENDING} — refund initiated, awaiting processing.</li>
 *   <li>{@link #REFUNDED} — refund processed.</li>
 * </ul>
 */
public enum PaymentStatus {
    CREATED,
    SIGNATURE_VERIFIED,
    CAPTURED,
    FAILED,
    REFUND_PENDING,
    REFUNDED
}
