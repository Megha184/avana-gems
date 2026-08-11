package com.avnagems.api.catalog.dto;

import com.avnagems.api.common.PageResponse;

public record CollectionDetailResponse(CollectionDto collection,
                                       PageResponse<ProductSummary> products) {}
