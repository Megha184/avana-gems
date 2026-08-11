package com.avnagems.api.catalog.dto;

import com.avnagems.api.catalog.CollectionType;
import jakarta.validation.constraints.*;

public record CollectionWriteRequest(
        @NotBlank @Size(max = 120) String name,
        @NotBlank @Pattern(regexp = "^[a-z0-9-]+$") @Size(max = 160) String slug,
        @NotNull CollectionType collectionType,
        int sortOrder,
        boolean active) {}
