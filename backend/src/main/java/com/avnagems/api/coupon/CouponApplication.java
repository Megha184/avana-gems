package com.avnagems.api.coupon;

import java.math.BigDecimal;

/**
 * Result of evaluating a coupon against an order subtotal.
 * When applicable, {@code discount} is the money amount (scale 2, HALF_UP)
 * to subtract from the subtotal before any prepaid discount.
 */
public record CouponApplication(
        Coupon coupon,
        BigDecimal discount,
        boolean applicable,
        String reason) {
}
