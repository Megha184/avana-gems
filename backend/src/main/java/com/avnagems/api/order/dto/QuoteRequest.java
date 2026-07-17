package com.avnagems.api.order.dto;

import com.avnagems.api.order.PaymentMode;
import jakarta.validation.constraints.NotNull;

public record QuoteRequest(@NotNull PaymentMode paymentMode) {
}
