package com.avnagems.api.order.dto;

import com.avnagems.api.order.PaymentMode;
import jakarta.validation.constraints.NotNull;

public record PlaceOrderRequest(
        @NotNull Long addressId,
        @NotNull PaymentMode paymentMode) {
}
