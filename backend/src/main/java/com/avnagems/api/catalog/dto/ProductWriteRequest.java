package com.avnagems.api.catalog.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.util.List;

public record ProductWriteRequest(
        @NotBlank @Size(max = 200) String name,
        @NotBlank @Pattern(regexp = "^[a-z0-9-]+$") @Size(max = 200) String slug,
        String description,
        @Size(max = 120) String certificationLabel,
        boolean sellingFast,
        boolean active,
        List<@Pattern(regexp = "^[a-z0-9-]+$") String> collectionSlugs,
        @Valid List<ImageWrite> images,
        @NotEmpty @Valid List<VariantWrite> variants,
        String taxCategory) {

    public record VariantWrite(
            @NotBlank @Size(max = 120) String label,
            @NotNull @DecimalMin("0.0") BigDecimal mrp,
            @NotNull @DecimalMin("0.0") BigDecimal sellingPrice,
            @NotNull @Min(0) Integer stockQty,
            @NotBlank @Size(max = 80) String sku) {

        @AssertTrue(message = "sellingPrice must be <= mrp")
        public boolean isPriceValid() {
            return mrp == null || sellingPrice == null || sellingPrice.compareTo(mrp) <= 0;
        }
    }

    public record ImageWrite(@NotBlank @Size(max = 500) String url, int sortOrder) {}
}
