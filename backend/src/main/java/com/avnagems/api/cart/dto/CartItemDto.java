package com.avnagems.api.cart.dto;

import java.math.BigDecimal;

public record CartItemDto(
        Long variantId,
        String productName,
        String productSlug,
        String variantLabel,
        String sku,
        BigDecimal unitMrp,
        BigDecimal unitSellingPrice,
        int qty,
        int stockQty,
        BigDecimal lineTotal,
        boolean inStock) {
}
