package com.avnagems.api.order.dto;

import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

/**
 * Admin refund request body ({@code POST /api/admin/orders/{id}/refund}). Both
 * fields are optional: a null {@code amount} refunds the full refundable amount
 * (per {@code PaymentService.refund}); {@code reason} is free-text audit context.
 */
public record AdminRefundRequest(
        @Positive BigDecimal amount,
        @Size(max = 500) String reason) {
}
