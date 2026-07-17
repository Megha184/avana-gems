package com.avnagems.api.common;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class PricingUtilTest {

    @Test
    void computesRoundedDiscount() {
        assertThat(PricingUtil.discountPercent(new BigDecimal("1999"), new BigDecimal("1499")))
                .isEqualTo(25); // 25.0125 -> 25
        assertThat(PricingUtil.discountPercent(new BigDecimal("1000"), new BigDecimal("750")))
                .isEqualTo(25);
        assertThat(PricingUtil.discountPercent(new BigDecimal("300"), new BigDecimal("200")))
                .isEqualTo(33); // 33.33 -> 33
    }

    @Test
    void zeroWhenNoDiscountOrBadInput() {
        assertThat(PricingUtil.discountPercent(new BigDecimal("500"), new BigDecimal("500"))).isZero();
        assertThat(PricingUtil.discountPercent(new BigDecimal("500"), new BigDecimal("600"))).isZero();
        assertThat(PricingUtil.discountPercent(BigDecimal.ZERO, new BigDecimal("10"))).isZero();
        assertThat(PricingUtil.discountPercent(null, new BigDecimal("10"))).isZero();
    }

    @Test
    void backsOutThreePercentGstFromInclusivePrice() {
        // 1030 inclusive @3% -> base 1000, gst 30.00
        BigDecimal gst = PricingUtil.inclusiveGstComponent(new BigDecimal("1030.00"), new BigDecimal("3"));
        assertThat(gst).isEqualByComparingTo("30.00");
    }

    @Test
    void backsOutEighteenPercentGst() {
        // 1180 inclusive @18% -> base 1000, gst 180.00
        BigDecimal gst = PricingUtil.inclusiveGstComponent(new BigDecimal("1180.00"), new BigDecimal("18"));
        assertThat(gst).isEqualByComparingTo("180.00");
    }

    @Test
    void roundsHalfUpToTwoDecimals() {
        BigDecimal gst = PricingUtil.inclusiveGstComponent(new BigDecimal("999.00"), new BigDecimal("3"));
        assertThat(gst).isEqualByComparingTo("29.10"); // 999 - 999/1.03 = 29.097... -> 29.10
    }

    @Test
    void returnsZeroForNonPositiveOrNullInputs() {
        assertThat(PricingUtil.inclusiveGstComponent(null, new BigDecimal("3"))).isEqualByComparingTo("0.00");
        assertThat(PricingUtil.inclusiveGstComponent(new BigDecimal("100"), null)).isEqualByComparingTo("0.00");
        assertThat(PricingUtil.inclusiveGstComponent(new BigDecimal("0"), new BigDecimal("3"))).isEqualByComparingTo("0.00");
        assertThat(PricingUtil.inclusiveGstComponent(new BigDecimal("100"), new BigDecimal("0"))).isEqualByComparingTo("0.00");
    }
}
