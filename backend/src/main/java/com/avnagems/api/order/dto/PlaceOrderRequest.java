package com.avnagems.api.order.dto;

import com.avnagems.api.order.PaymentMode;
import jakarta.validation.constraints.NotNull;

/**
 * Cart checkout placement request. {@code couponCode} is optional — at most
 * one coupon per order (a single field cannot carry more than one); pattern
 * and applicability validation live in {@code CouponService.evaluate}.
 */
public record PlaceOrderRequest(
        @NotNull Long addressId,
        @NotNull PaymentMode paymentMode,
        String couponCode) {
}
