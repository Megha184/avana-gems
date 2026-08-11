package com.avnagems.api.catalog.dto;

import java.math.BigDecimal;

public record ProductSummary(Long id, String name, String slug, String imageUrl,
                             BigDecimal mrp, BigDecimal sellingPrice, int discountPercent,
                             BigDecimal avgRating, int reviewCount,
                             boolean sellingFast, boolean soldOut) {}
