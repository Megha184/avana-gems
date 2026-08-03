package com.avnagems.api.order.dto;

import java.math.BigDecimal;
import java.time.Instant;

/** Row shape for the admin order list ({@code GET /api/admin/orders}). */
public record AdminOrderSummaryDto(
        Long id,
        String status,
        String paymentMode,
        BigDecimal total,
        int itemCount,
        String customerEmail,
        Instant createdAt) {
}
