package com.avnagems.api.order;

import java.math.BigDecimal;

/**
 * Config-driven quote result for a set of priced cart lines, a payment mode and an
 * optional coupon (LLD-1). All money fields are NUMERIC(10,2), rounded HALF_UP.
 *
 * <p>Invariant: {@code total = subtotal - couponDiscount - prepaidDiscount + codFee}.
 * gstAmount is a breakout WITHIN total, never added on top. At most one of
 * prepaidDiscount (ONLINE) and codFee (COD) is non-zero.
 *
 * <p>{@code codAllowed} reports the LLD-1 COD cap guard: whether
 * {@code couponedBase + codFee <= pricing.cod.maxOrderTotal} (always true when no cap
 * is configured). Callers placing a COD order must reject with 422 COD_NOT_AVAILABLE
 * when it is false.
 */
public record PriceBreakdown(
        BigDecimal subtotal,
        BigDecimal couponDiscount,
        BigDecimal prepaidDiscount,
        BigDecimal codFee,
        BigDecimal gstAmount,
        BigDecimal total,
        boolean codAllowed) {
}
