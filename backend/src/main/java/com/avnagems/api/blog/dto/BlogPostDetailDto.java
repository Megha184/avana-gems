package com.avnagems.api.blog.dto;

import java.time.Instant;

/** Full-article shape for the public post page ({@code GET /api/blog/{slug}}). */
public record BlogPostDetailDto(
        Long id,
        String slug,
        String title,
        String category,
        String excerpt,
        String body,
        String coverImageUrl,
        Instant publishedAt) {
}
