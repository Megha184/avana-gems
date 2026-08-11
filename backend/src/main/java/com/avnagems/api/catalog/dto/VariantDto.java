package com.avnagems.api.catalog.dto;

import java.math.BigDecimal;

public record VariantDto(Long id, String label, BigDecimal mrp, BigDecimal sellingPrice,
                         int discountPercent, int stockQty, String sku, boolean soldOut) {}
