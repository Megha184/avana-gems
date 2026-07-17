package com.avnagems.api.order.dto;

import com.avnagems.api.cart.dto.CartItemDto;
import com.avnagems.api.order.PriceBreakdown;
import java.util.List;

public record CheckoutQuoteDto(List<CartItemDto> items, PriceBreakdown breakdown) {
}
