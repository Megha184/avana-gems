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
}
