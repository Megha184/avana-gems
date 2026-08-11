package com.avnagems.api.order.dto;

import com.avnagems.api.payment.dto.PaymentInitResponse;
import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * Result of placing an order ({@code POST /api/orders}, buy-now).
 *
 * <p>Record union over the two payment modes: for COD it carries the
 * confirmed {@link OrderDto} and {@code payment} is null (omitted from the
 * JSON response); for ONLINE it carries the PENDING_PAYMENT {@link OrderDto}
 * plus the {@link PaymentInitResponse} fields the client needs to open the
 * Razorpay checkout.</p>
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record OrderCreateResult(OrderDto order, PaymentInitResponse payment) {
}
