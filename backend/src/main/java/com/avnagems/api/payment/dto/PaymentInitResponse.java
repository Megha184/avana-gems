package com.avnagems.api.payment.dto;

/**
 * Payment initiation fields returned to the client so it can open the
 * Razorpay checkout.
 *
 * <p>Carries only the <b>public</b> key id — the key secret and webhook
 * secret never leave the backend.</p>
 *
 * @param orderId         local order id (PENDING_PAYMENT)
 * @param razorpayOrderId Razorpay order id ({@code order_...})
 * @param keyId           public Razorpay key id
 * @param amountPaise     order total in paise ({@code total × 100})
 * @param currency        ISO currency code (e.g. {@code INR})
 */
public record PaymentInitResponse(
        Long orderId,
        String razorpayOrderId,
        String keyId,
        long amountPaise,
        String currency) {
}
