package com.avnagems.api.common;

import com.avnagems.api.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import static org.assertj.core.api.Assertions.assertThat;

class PricingPropertiesIT extends AbstractIntegrationTest {

    @Autowired PricingProperties pricing;

    @Test
    void bindsGstRatesWithDefaultFallback() {
        assertThat(pricing.getGst().rateFor("GEMSTONE_JEWELLERY")).isEqualByComparingTo("3");
        assertThat(pricing.getGst().rateFor("SOMETHING_ELSE")).isEqualByComparingTo("18");
    }

    @Test
    void bindsCodAndPrepaidValues() {
        assertThat(pricing.getCod().getFee()).isEqualByComparingTo("50");
        assertThat(pricing.getCod().getMaxOrderTotal()).isEqualByComparingTo("5000");
        assertThat(pricing.getPrepaidDiscountPercent()).isEqualByComparingTo("5");
    }
}
