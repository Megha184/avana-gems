package com.avnagems.api.cart.dto;

import jakarta.validation.constraints.NotNull;

public record AddItemRequest(@NotNull Long variantId, int qty) {
}
