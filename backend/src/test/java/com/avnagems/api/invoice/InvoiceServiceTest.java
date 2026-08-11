package com.avnagems.api.invoice;

import com.avnagems.api.common.PricingProperties;
import com.avnagems.api.coupon.CouponApplication;
import com.avnagems.api.order.Order;
import com.avnagems.api.order.OrderItem;
import com.avnagems.api.order.OrderPricingService;
import com.avnagems.api.order.OrderPricingService.PricedLine;
import com.avnagems.api.order.PaymentMode;
import com.avnagems.api.order.PriceBreakdown;
import java.lang.reflect.Field;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Invoice GST correctness (Requirements 6.1, 6.2, FIX 5): the invoice GST total
 * must equal the stored {@code order.gst_amount} that {@link OrderPricingService}
 * computes on the discount-adjusted (and COD-fee-inclusive) basis, and the printed
 * totals must reconcile to the stored order total. Built by pricing a real line set
 * and persisting the resulting breakdown onto the order, exactly as placement does.
 */
class InvoiceServiceTest {

    private static final String GEMSTONE = "GEMSTONE_JEWELLERY";
    private static final String COLLECTIBLE = "COLLECTIBLE";

    private final PricingProperties pricing = pricingProperties();
    private final OrderPricingService pricingService = new OrderPricingService(pricing);
    private final InvoiceService invoiceService =
            new InvoiceService(invoiceProperties(), pricing);

    private static PricingProperties pricingProperties() {
        PricingProperties p = new PricingProperties();
        p.getGst().setDefaultRatePercent(new BigDecimal("18"));
        p.getGst().getRates().put(GEMSTONE, new BigDecimal("3"));
        p.getCod().setFee(new BigDecimal("50"));
        p.getCod().setMaxOrderTotal(new BigDecimal("100000"));
        p.setPrepaidDiscountPercent(new BigDecimal("5"));
        return p;
    }

    private static InvoiceProperties invoiceProperties() {
        InvoiceProperties p = new InvoiceProperties();
        p.setGstin("22AAAAA0000A1Z5");
        p.setLegalName("Avna Gems");
        p.setAddress("Jaipur, India");
        return p;
    }

    private static List<PricedLine> lines() {
        return List.of(
                new PricedLine(new BigDecimal("500.00"), 2, GEMSTONE),   // 1000 @3%
                new PricedLine(new BigDecimal("1000.00"), 1, COLLECTIBLE)); // 1000 @18%
    }

    private Order orderFrom(PriceBreakdown b, String couponCode) {
        Order order = new Order();
        order.setSubtotal(b.subtotal());
        order.setCouponDiscount(b.couponDiscount());
        order.setPrepaidDiscount(b.prepaidDiscount());
        order.setCodFee(b.codFee());
        order.setGstAmount(b.gstAmount());
        order.setTotal(b.total());
        order.setCouponCode(couponCode);
        for (PricedLine line : lines()) {
            OrderItem item = new OrderItem();
            item.setProductName("Item");
            item.setVariantLabel(line.taxCategory());
            item.setQty(line.qty());
            item.setUnitSellingPrice(line.unitSellingPrice());
            item.setGstRatePercent(pricing.getGst().rateFor(line.taxCategory()));
            item.setLineTotal(line.unitSellingPrice()
                    .multiply(BigDecimal.valueOf(line.qty()))
                    .setScale(2, RoundingMode.HALF_UP));
            order.addItem(item);
        }
        return order;
    }

    @Test
    void couponedOnlineOrderInvoiceGstEqualsStoredGst() {
        CouponApplication coupon =
                new CouponApplication(null, new BigDecimal("100.00"), true, null);
        PriceBreakdown b = pricingService.quote(lines(), PaymentMode.ONLINE, coupon);
        Order order = orderFrom(b, "SAVE100");

        assertThat(invoiceService.invoiceGstTotal(order))
                .isEqualByComparingTo(order.getGstAmount());
        // Totals reconcile: Subtotal − Coupon − Prepaid + COD = Invoice Total.
        assertThat(order.getSubtotal()
                .subtract(order.getCouponDiscount())
                .subtract(order.getPrepaidDiscount())
                .add(order.getCodFee()))
                .isEqualByComparingTo(order.getTotal());
    }

    @Test
    void codOrderInvoiceGstIncludesCodFeeAndEqualsStoredGst() {
        PriceBreakdown b = pricingService.quote(lines(), PaymentMode.COD, null);
        Order order = orderFrom(b, null);

        assertThat(order.getCodFee()).isGreaterThan(BigDecimal.ZERO);
        assertThat(invoiceService.invoiceGstTotal(order))
                .isEqualByComparingTo(order.getGstAmount());
        assertThat(order.getSubtotal()
                .subtract(order.getCouponDiscount())
                .subtract(order.getPrepaidDiscount())
                .add(order.getCodFee()))
                .isEqualByComparingTo(order.getTotal());
    }

    @Test
    void renderedPdfIsNonEmptyForCouponedOrder() {
        CouponApplication coupon =
                new CouponApplication(null, new BigDecimal("100.00"), true, null);
        PriceBreakdown b = pricingService.quote(lines(), PaymentMode.ONLINE, coupon);
        Order order = orderFrom(b, "SAVE100");
        order.setShipName("Home");
        order.setShipLine1("123 Main St");
        order.setShipCity("Jaipur");
        order.setShipState("Rajasthan");
        order.setShipPincode("302001");
        order.setShipPhone("9876543210");
        setCreatedAt(order, Instant.now());

        byte[] pdf = invoiceService.renderPdf(order);
        assertThat(pdf).isNotEmpty();
    }

    /** {@code created_at} is DB-populated (no setter); set it directly for rendering. */
    private static void setCreatedAt(Order order, Instant value) {
        try {
            Field field = Order.class.getDeclaredField("createdAt");
            field.setAccessible(true);
            field.set(order, value);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }
}
