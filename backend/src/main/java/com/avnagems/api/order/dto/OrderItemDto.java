package com.avnagems.api.order.dto;

import java.math.BigDecimal;

public record OrderItemDto(
        String productName,
        String variantLabel,
        String sku,
        int qty,
        BigDecimal unitMrp,
        BigDecimal unitSellingPrice,
        BigDecimal lineTotal) {
}
