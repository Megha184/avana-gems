package com.avnagems.api.review.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record ReviewWriteRequest(
        @NotNull Long productId,
        @NotNull Long orderId,
        @NotNull @Min(value = 1, message = "rating must be between 1 and 5")
        @Max(value = 5, message = "rating must be between 1 and 5") Integer rating,
        @Size(max = 160, message = "title must be at most 160 characters") String title,
        @Size(max = 2000, message = "body must be at most 2000 characters") String body) {
}
