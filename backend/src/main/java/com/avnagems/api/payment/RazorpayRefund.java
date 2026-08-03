package com.avnagems.api.payment;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Razorpay Refunds API response — only the fields the refund flow and
 * pending-refund reconciliation poll need.
 *
 * @param id        Razorpay refund id ({@code rfnd_...})
 * @param paymentId Razorpay payment id the refund applies to
 * @param amount    refunded amount in paise
 * @param status    {@code pending}, {@code processed}, or {@code failed}
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record RazorpayRefund(
        String id,
        @JsonProperty("payment_id") String paymentId,
        long amount,
        String status) {
}
