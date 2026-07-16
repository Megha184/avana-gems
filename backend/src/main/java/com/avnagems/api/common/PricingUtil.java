package com.avnagems.api.common;

import java.math.BigDecimal;
import java.math.RoundingMode;

public final class PricingUtil {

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
}
