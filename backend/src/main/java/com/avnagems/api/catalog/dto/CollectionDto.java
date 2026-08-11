package com.avnagems.api.catalog.dto;

import com.avnagems.api.catalog.CollectionType;

public record CollectionDto(Long id, String name, String slug,
                            CollectionType collectionType, int sortOrder) {}
