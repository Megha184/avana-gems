package com.avnagems.api.order.dto;

import java.math.BigDecimal;
import java.time.Instant;

public record OrderSummaryDto(
        Long id,
        String status,
        String paymentMode,
        BigDecimal total,
        int itemCount,
        Instant createdAt) {
}
