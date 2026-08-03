package com.avnagems.api.order;

import com.avnagems.api.common.PricingProperties;
import com.avnagems.api.common.PricingUtil;
import com.avnagems.api.coupon.CouponApplication;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import org.springframework.stereotype.Service;

/**
 * Pure, config-driven quote engine (LLD-1): turns priced cart lines, a payment mode and
 * an optional coupon into a {@link PriceBreakdown}. No database access — fully
 * unit-testable.
 *
 * <p>Normative order of operations: the coupon discount applies to the subtotal FIRST,
 * then the prepaid discount percent applies to the couponed base (ONLINE) or the COD fee
 * is added (COD). {@code total = subtotal − couponDiscount − prepaidDiscount + codFee},
 * every money field at scale 2, HALF_UP.
 */
@Service
public class OrderPricingService {

    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);
    private static final BigDecimal ZERO_2DP = new BigDecimal("0.00");

    private final PricingProperties pricingProperties;

    public OrderPricingService(PricingProperties pricingProperties) {
        this.pricingProperties = pricingProperties;
    }

    /** No-coupon quote — delegates to {@link #quote(List, PaymentMode, CouponApplication)}. */
    public PriceBreakdown quote(List<PricedLine> lines, PaymentMode mode) {
        return quote(lines, mode, null);
    }

    /**
     * LLD-1 total computation.
     *
     * @param coupon result of {@code CouponService.evaluate} on this exact subtotal, or
     *               {@code null} when no coupon is applied. A non-applicable application
     *               contributes a zero discount.
     */
    public PriceBreakdown quote(List<PricedLine> lines, PaymentMode mode, CouponApplication coupon) {
        // 1. Subtotal: server-side prices only. lineTotal_i = unitSellingPrice_i × qty_i (2dp HALF_UP).
        BigDecimal subtotal = ZERO_2DP;
        for (PricedLine line : lines) {
            subtotal = subtotal.add(lineTotal(line));
        }
        subtotal = subtotal.setScale(2, RoundingMode.HALF_UP);

        // 2. Coupon discount — applied to subtotal FIRST. CouponService computes the raw
        //    amount (PERCENT: subtotal × value/100; FLAT: coupon value); clamp to subtotal
        //    so the couponed base is never negative.
        BigDecimal couponDiscount = (coupon != null && coupon.applicable() && coupon.discount() != null)
                ? coupon.discount().min(subtotal).max(BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP)
                : ZERO_2DP;
        BigDecimal couponedBase = subtotal.subtract(couponDiscount); // ≥ 0

        // 3. Mode-dependent adjustment on the couponed base.
        //    Prepaid_Discount is zero for COD; COD_Fee is zero for ONLINE.
        BigDecimal prepaidDiscount = ZERO_2DP;
        BigDecimal codFee = ZERO_2DP;
        if (mode == PaymentMode.COD) {
            codFee = pricingProperties.getCod().getFee().setScale(2, RoundingMode.HALF_UP);
        } else {
            prepaidDiscount = couponedBase
                    .multiply(pricingProperties.getPrepaidDiscountPercent())
                    .divide(HUNDRED, 2, RoundingMode.HALF_UP);
        }

        // COD cap guard (LLD-1): couponedBase + codFee must not exceed cod.maxOrderTotal.
        // Reported as a flag; COD placement callers must reject with 422 COD_NOT_AVAILABLE.
        // Evaluated with the configured fee for both modes so ONLINE quotes stay informative.
        BigDecimal maxOrderTotal = pricingProperties.getCod().getMaxOrderTotal();
        BigDecimal feeIfCod = pricingProperties.getCod().getFee().setScale(2, RoundingMode.HALF_UP);
        boolean codAllowed = maxOrderTotal == null
                || couponedBase.add(feeIfCod).compareTo(maxOrderTotal) <= 0;

        // 4. Total — the normative formula: subtotal − couponDiscount − prepaidDiscount + codFee.
        BigDecimal total = subtotal.subtract(couponDiscount)
                .subtract(prepaidDiscount)
                .add(codFee)
                .setScale(2, RoundingMode.HALF_UP);

        // 5. GST backout (informational component WITHIN the inclusive total).
        //    Discounts reduce each line's taxable gross proportionally; the COD fee is
        //    taxed at the default rate.
        BigDecimal gstAmount = sumLineGstComponents(lines, subtotal, couponDiscount, prepaidDiscount);
        if (codFee.compareTo(BigDecimal.ZERO) > 0) {
            gstAmount = gstAmount.add(PricingUtil.inclusiveGstComponent(
                    codFee, pricingProperties.getGst().getDefaultRatePercent()));
        }
        gstAmount = gstAmount.setScale(2, RoundingMode.HALF_UP);

        return new PriceBreakdown(
                subtotal, couponDiscount, prepaidDiscount, codFee, gstAmount, total, codAllowed);
    }

    /**
     * Sums per-line GST components where each line's effective gross is its line total
     * scaled by the discounted-goods ratio:
     * {@code effectiveLineGross_i = lineTotal_i × (subtotal − discounts) / subtotal}.
     */
    private BigDecimal sumLineGstComponents(
            List<PricedLine> lines,
            BigDecimal subtotal,
            BigDecimal couponDiscount,
            BigDecimal prepaidDiscount) {
        if (subtotal.compareTo(BigDecimal.ZERO) <= 0) {
            return ZERO_2DP;
        }
        BigDecimal discountedGoodsGross = subtotal.subtract(couponDiscount).subtract(prepaidDiscount);
        BigDecimal gstAmount = ZERO_2DP;
        for (PricedLine line : lines) {
            BigDecimal effectiveLineGross = lineTotal(line)
                    .multiply(discountedGoodsGross)
                    .divide(subtotal, 2, RoundingMode.HALF_UP);
            BigDecimal rate = pricingProperties.getGst().rateFor(line.taxCategory());
            gstAmount = gstAmount.add(PricingUtil.inclusiveGstComponent(effectiveLineGross, rate));
        }
        return gstAmount;
    }

    private static BigDecimal lineTotal(PricedLine line) {
        return line.unitSellingPrice()
                .multiply(BigDecimal.valueOf(line.qty()))
                .setScale(2, RoundingMode.HALF_UP);
    }

    public record PricedLine(BigDecimal unitSellingPrice, int qty, String taxCategory) {
    }
}
