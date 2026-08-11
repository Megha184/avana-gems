package com.avnagems.api.catalog.dto;

import java.math.BigDecimal;
import java.util.List;

public record ProductDetail(Long id, String name, String slug, String description,
                            String certificationLabel, BigDecimal avgRating, int reviewCount,
                            boolean sellingFast, boolean soldOut,
                            List<ImageDto> images, List<VariantDto> variants,
                            List<CollectionDto> collections, List<ProductSummary> related) {}
