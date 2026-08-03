package com.avnagems.api.order.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record OrderDto(
        Long id,
        String status,
        String paymentMode,
        BigDecimal subtotal,
        String couponCode,
        BigDecimal couponDiscount,
        BigDecimal gstAmount,
        BigDecimal codFee,
        BigDecimal prepaidDiscount,
        BigDecimal total,
        ShipTo shipTo,
        List<OrderItemDto> items,
        Instant createdAt) {

    public record ShipTo(
            String name,
            String line1,
            String line2,
            String city,
            String state,
            String pincode,
            String phone) {
    }
}
