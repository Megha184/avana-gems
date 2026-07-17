package com.avnagems.api.order;

import java.math.BigDecimal;

/**
 * Config-driven quote result for a set of priced cart lines and a payment mode.
 * All money fields are scale 2. gstAmount is a breakout WITHIN subtotal, not added on top.
 */
public record PriceBreakdown(
        BigDecimal subtotal,
        BigDecimal gstAmount,
        BigDecimal codFee,
        BigDecimal prepaidDiscount,
        BigDecimal total,
        boolean codAllowed) {
}
