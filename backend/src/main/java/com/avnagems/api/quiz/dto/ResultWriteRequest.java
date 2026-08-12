package com.avnagems.api.quiz.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Upsert a quiz result by {@code resultKey} ({@code PUT /api/admin/quiz/results}).
 */
public record ResultWriteRequest(
        @NotBlank @Size(max = 64) String resultKey,
        @NotBlank @Size(max = 160) String title,
        @NotBlank String description,
        @Size(max = 80) String ctaLabel,
        @Size(max = 300) String ctaHref,
        @Size(max = 300) String imageUrl,
        int sortOrder,
        boolean active) {
}
