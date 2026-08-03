package com.avnagems.api.order.dto;

import com.avnagems.api.order.OrderStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/** Detail shape for the admin order view ({@code GET /api/admin/orders/{id}}). */
public record AdminOrderDetailDto(
        Long id,
        String status,
        String paymentMode,
        BigDecimal subtotal,
        BigDecimal couponDiscount,
        BigDecimal gstAmount,
        BigDecimal codFee,
        BigDecimal prepaidDiscount,
        BigDecimal total,
        OrderDto.ShipTo shipTo,
        List<OrderItemDto> items,
        String customerEmail,
        String trackingRef,
        String courier,
        boolean needsManualReview,
        String needsManualReviewReason,
        Instant createdAt,
        List<OrderStatus> nextTransitions) {
}
