package com.avnagems.api.order.dto;

import com.avnagems.api.order.PaymentMode;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/**
 * Buy-now direct checkout request ({@code POST /api/orders/buy-now}): a single
 * variant line bypassing the cart. {@code couponCode} is optional — at most one
 * coupon per order; pattern and applicability validation live in
 * {@code CouponService.evaluate}. No price fields — pricing is entirely
 * server-authoritative (Requirement 2.1).
 */
public record BuyNowRequest(
        @NotNull Long variantId,
        @Min(1) int qty,
        @NotNull Long addressId,
        @NotNull PaymentMode paymentMode,
        String couponCode) {
}
