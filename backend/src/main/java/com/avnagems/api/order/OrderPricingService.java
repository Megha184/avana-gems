package com.avnagems.api.order;

import com.avnagems.api.common.PricingProperties;
import com.avnagems.api.common.PricingUtil;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import org.springframework.stereotype.Service;

/**
 * Pure, config-driven quote engine: turns priced cart lines + a payment mode into a
 * {@link PriceBreakdown}. No database access — fully unit-testable.
 */
@Service
public class OrderPricingService {

    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    private final PricingProperties pricingProperties;

    public OrderPricingService(PricingProperties pricingProperties) {
        this.pricingProperties = pricingProperties;
    }

    public PriceBreakdown quote(List<PricedLine> lines, PaymentMode mode) {
        BigDecimal subtotal = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        BigDecimal gstAmount = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);

        for (PricedLine line : lines) {
            BigDecimal lineTotal = line.unitSellingPrice()
                    .multiply(BigDecimal.valueOf(line.qty()))
                    .setScale(2, RoundingMode.HALF_UP);
            subtotal = subtotal.add(lineTotal);

            BigDecimal rate = pricingProperties.getGst().rateFor(line.taxCategory());
            gstAmount = gstAmount.add(PricingUtil.inclusiveGstComponent(lineTotal, rate));
        }
        subtotal = subtotal.setScale(2, RoundingMode.HALF_UP);
        gstAmount = gstAmount.setScale(2, RoundingMode.HALF_UP);

        BigDecimal maxOrderTotal = pricingProperties.getCod().getMaxOrderTotal();
        boolean codAllowed = maxOrderTotal == null || subtotal.compareTo(maxOrderTotal) <= 0;

        BigDecimal codFee;
        BigDecimal prepaidDiscount;
        BigDecimal total;
        if (mode == PaymentMode.COD) {
            codFee = pricingProperties.getCod().getFee().setScale(2, RoundingMode.HALF_UP);
            prepaidDiscount = new BigDecimal("0.00");
            total = subtotal.add(codFee).setScale(2, RoundingMode.HALF_UP);
        } else {
            codFee = new BigDecimal("0.00");
            prepaidDiscount = subtotal
                    .multiply(pricingProperties.getPrepaidDiscountPercent())
                    .divide(HUNDRED, 2, RoundingMode.HALF_UP);
            total = subtotal.subtract(prepaidDiscount).setScale(2, RoundingMode.HALF_UP);
        }

        return new PriceBreakdown(subtotal, gstAmount, codFee, prepaidDiscount, total, codAllowed);
    }

    public record PricedLine(BigDecimal unitSellingPrice, int qty, String taxCategory) {
    }
}
