package com.avnagems.api.blog.dto;

import java.time.Instant;

/** List-row shape for the public blog rail/journal ({@code GET /api/blog}). */
public record BlogPostSummaryDto(
        Long id,
        String slug,
        String title,
        String category,
        String excerpt,
        String coverImageUrl,
        Instant publishedAt) {
}
