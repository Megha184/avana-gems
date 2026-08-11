package com.avnagems.api.common;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Map;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Component
@ConfigurationProperties(prefix = "avna.pricing")
public class PricingProperties {

    private Gst gst = new Gst();
    private Cod cod = new Cod();
    private BigDecimal prepaidDiscountPercent = BigDecimal.ZERO;

    public Gst getGst() { return gst; }
    public void setGst(Gst gst) { this.gst = gst; }
    public Cod getCod() { return cod; }
    public void setCod(Cod cod) { this.cod = cod; }
    public BigDecimal getPrepaidDiscountPercent() { return prepaidDiscountPercent; }
    public void setPrepaidDiscountPercent(BigDecimal p) { this.prepaidDiscountPercent = p; }

    public static class Gst {
        private BigDecimal defaultRatePercent = BigDecimal.ZERO;
        private Map<String, BigDecimal> rates = new HashMap<>();

        public BigDecimal getDefaultRatePercent() { return defaultRatePercent; }
        public void setDefaultRatePercent(BigDecimal r) { this.defaultRatePercent = r; }
        public Map<String, BigDecimal> getRates() { return rates; }
        public void setRates(Map<String, BigDecimal> rates) { this.rates = rates; }

        /** Rate for a tax category, falling back to the default rate for unmapped categories. */
        public BigDecimal rateFor(String category) {
            if (category == null) return defaultRatePercent;
            return rates.getOrDefault(category, defaultRatePercent);
        }
    }

    public static class Cod {
        private BigDecimal fee = BigDecimal.ZERO;
        private BigDecimal maxOrderTotal;

        public BigDecimal getFee() { return fee; }
        public void setFee(BigDecimal fee) { this.fee = fee; }
        public BigDecimal getMaxOrderTotal() { return maxOrderTotal; }
        public void setMaxOrderTotal(BigDecimal m) { this.maxOrderTotal = m; }
    }
}
