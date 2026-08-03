package com.avnagems.api.order;

import com.avnagems.api.common.PricingProperties;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class OrderPricingServiceTest {

    private PricingProperties properties() {
        PricingProperties props = new PricingProperties();
        props.getGst().setDefaultRatePercent(new BigDecimal("18"));
        props.getGst().setRates(Map.of("GEMSTONE_JEWELLERY", new BigDecimal("3")));
        props.getCod().setFee(new BigDecimal("50"));
        props.getCod().setMaxOrderTotal(new BigDecimal("5000"));
        props.setPrepaidDiscountPercent(new BigDecimal("5"));
        return props;
    }

    @Test
    void quotesCodOrderWithGstBreakoutAndCodFee() {
        OrderPricingService service = new OrderPricingService(properties());
        List<OrderPricingService.PricedLine> lines = List.of(
                new OrderPricingService.PricedLine(new BigDecimal("1030"), 1, "GEMSTONE_JEWELLERY"),
                new OrderPricingService.PricedLine(new BigDecimal("1180"), 1, "OTHER"));

        PriceBreakdown breakdown = service.quote(lines, PaymentMode.COD);

        assertThat(breakdown.subtotal()).isEqualByComparingTo("2210.00");
        assertThat(breakdown.couponDiscount()).isEqualByComparingTo("0.00");
        // 30.00 (3% line) + 180.00 (18% line) + 7.63 (COD fee taxed at default 18%)
        assertThat(breakdown.gstAmount()).isEqualByComparingTo("217.63");
        assertThat(breakdown.codFee()).isEqualByComparingTo("50.00");
        assertThat(breakdown.prepaidDiscount()).isEqualByComparingTo("0.00");
        assertThat(breakdown.total()).isEqualByComparingTo("2260.00");
        assertThat(breakdown.codAllowed()).isTrue();
    }

    @Test
    void quotesOnlineOrderWithPrepaidDiscount() {
        OrderPricingService service = new OrderPricingService(properties());
        List<OrderPricingService.PricedLine> lines = List.of(
                new OrderPricingService.PricedLine(new BigDecimal("1030"), 1, "GEMSTONE_JEWELLERY"),
                new OrderPricingService.PricedLine(new BigDecimal("1180"), 1, "OTHER"));

        PriceBreakdown breakdown = service.quote(lines, PaymentMode.ONLINE);

        assertThat(breakdown.subtotal()).isEqualByComparingTo("2210.00");
        assertThat(breakdown.couponDiscount()).isEqualByComparingTo("0.00");
        // Discount scales taxable gross by 0.95: 28.50 (3% on 978.50) + 171.00 (18% on 1121.00)
        assertThat(breakdown.gstAmount()).isEqualByComparingTo("199.50");
        assertThat(breakdown.codFee()).isEqualByComparingTo("0.00");
        assertThat(breakdown.prepaidDiscount()).isEqualByComparingTo("110.50");
        assertThat(breakdown.total()).isEqualByComparingTo("2099.50");
        assertThat(breakdown.codAllowed()).isTrue();
    }

    @Test
    void codNotAllowedWhenSubtotalExceedsMaxOrderTotal() {
        OrderPricingService service = new OrderPricingService(properties());
        List<OrderPricingService.PricedLine> lines = List.of(
                new OrderPricingService.PricedLine(new BigDecimal("6000"), 1, "OTHER"));

        PriceBreakdown breakdown = service.quote(lines, PaymentMode.COD);

        assertThat(breakdown.subtotal()).isEqualByComparingTo("6000.00");
        assertThat(breakdown.codAllowed()).isFalse();
    }
}
