package com.avnagems.api.order.dto;

import com.avnagems.api.order.PaymentMode;
import jakarta.validation.constraints.NotNull;

/**
 * Checkout quote request. {@code couponCode} is optional — at most one coupon
 * per quote; the quote evaluates the coupon without redeeming it.
 */
public record QuoteRequest(@NotNull PaymentMode paymentMode, String couponCode) {
}
