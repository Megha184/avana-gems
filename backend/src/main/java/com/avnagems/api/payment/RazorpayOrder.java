package com.avnagems.api.payment;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * Razorpay Orders API response — only the fields the payment flow needs.
 *
 * @param id       Razorpay order id ({@code order_...})
 * @param status   {@code created}, {@code attempted}, or {@code paid}
 * @param amount   order amount in paise
 * @param currency ISO currency code (e.g. {@code INR})
 * @param receipt  merchant-supplied receipt reference
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record RazorpayOrder(
        String id,
        String status,
        long amount,
        String currency,
        String receipt) {
}
