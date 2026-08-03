package com.avnagems.api.common;

import java.math.BigDecimal;
import java.math.RoundingMode;

public final class PricingUtil {

    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    private PricingUtil() {}

    /**
     * Discount percentage as a whole number, half-up, clamped to [0,100].
     * Returns 0 when mrp is null/&le;0 or selling &ge; mrp.
     */
    public static int discountPercent(BigDecimal mrp, BigDecimal sellingPrice) {
        if (mrp == null || sellingPrice == null
                || mrp.compareTo(BigDecimal.ZERO) <= 0
                || sellingPrice.compareTo(mrp) >= 0) {
            return 0;
        }
        BigDecimal pct = mrp.subtract(sellingPrice)
                .multiply(BigDecimal.valueOf(100))
                .divide(mrp, 0, RoundingMode.HALF_UP);
        int value = pct.intValue();
        return Math.max(0, Math.min(100, value));
    }

    /**
     * GST component contained within a GST-inclusive gross amount, for the given
     * whole-or-fractional rate percent. gst = gross - gross / (1 + rate/100).
     * Rounded HALF_UP to 2 decimals. Returns 0.00 when gross null/&le;0 or rate null/&le;0.
     */
    public static BigDecimal inclusiveGstComponent(BigDecimal grossInclusive, BigDecimal ratePercent) {
        if (grossInclusive == null || ratePercent == null
                || grossInclusive.compareTo(BigDecimal.ZERO) <= 0
                || ratePercent.compareTo(BigDecimal.ZERO) <= 0) {
            return new BigDecimal("0.00");
        }
        BigDecimal divisor = BigDecimal.ONE.add(ratePercent.divide(HUNDRED, 10, RoundingMode.HALF_UP));
        BigDecimal base = grossInclusive.divide(divisor, 2, RoundingMode.HALF_UP);
        return grossInclusive.subtract(base).setScale(2, RoundingMode.HALF_UP);
    }

    /**
     * GST component of a single line after order-level discounts are spread across
     * the goods proportionally: the line's taxable gross is scaled by
     * {@code (subtotal − couponDiscount − prepaidDiscount) / subtotal} (2dp HALF_UP)
     * before the inclusive GST backout. This is the shared basis used by both the
     * pricing engine's stored {@code gst_amount} and the invoice's per-line GST, so
     * the invoice GST total reconciles exactly with the stored order GST.
     * Returns 0.00 when subtotal is null/&le;0.
     */
    public static BigDecimal discountScaledLineGst(
            BigDecimal lineGross,
            BigDecimal subtotal,
            BigDecimal couponDiscount,
            BigDecimal prepaidDiscount,
            BigDecimal ratePercent) {
        if (subtotal == null || subtotal.compareTo(BigDecimal.ZERO) <= 0) {
            return new BigDecimal("0.00");
        }
        BigDecimal coupon = couponDiscount == null ? BigDecimal.ZERO : couponDiscount;
        BigDecimal prepaid = prepaidDiscount == null ? BigDecimal.ZERO : prepaidDiscount;
        BigDecimal discountedGoodsGross = subtotal.subtract(coupon).subtract(prepaid);
        BigDecimal effectiveLineGross = lineGross
                .multiply(discountedGoodsGross)
                .divide(subtotal, 2, RoundingMode.HALF_UP);
        return inclusiveGstComponent(effectiveLineGross, ratePercent);
    }
}
