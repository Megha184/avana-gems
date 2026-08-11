package com.avnagems.api.payment;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Razorpay Payments API response — only the fields the reconciliation poll
 * and confirmation flow need.
 *
 * @param id               Razorpay payment id ({@code pay_...})
 * @param orderId          Razorpay order id the payment was made against
 * @param status           {@code created}, {@code authorized}, {@code captured},
 *                         {@code refunded}, or {@code failed}
 * @param amount           payment amount in paise
 * @param method           payment method (e.g. {@code upi}, {@code card})
 * @param errorCode        Razorpay error code when the payment failed, else null
 * @param errorDescription human-readable failure description, else null
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record RazorpayPayment(
        String id,
        @JsonProperty("order_id") String orderId,
        String status,
        long amount,
        String method,
        @JsonProperty("error_code") String errorCode,
        @JsonProperty("error_description") String errorDescription) {
}
