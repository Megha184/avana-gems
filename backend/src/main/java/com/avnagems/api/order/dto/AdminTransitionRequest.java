package com.avnagems.api.order.dto;

import com.avnagems.api.order.OrderStatus;
import jakarta.validation.constraints.NotNull;

/**
 * Admin transition request body ({@code POST /api/admin/orders/{id}/transition}).
 * {@code trackingRef}/{@code courier} are only required for FULFILLED → SHIPPED —
 * enforced by {@code OrderService.transition}, not here.
 */
public record AdminTransitionRequest(
        @NotNull OrderStatus target,
        String trackingRef,
        String courier) {
}
