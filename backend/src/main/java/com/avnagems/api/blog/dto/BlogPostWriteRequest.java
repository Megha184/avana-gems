package com.avnagems.api.blog.dto;

import jakarta.validation.constraints.NotBlank;
import java.time.Instant;

/**
 * Admin create/update request. The slug is used verbatim (already
 * URL-safe); a slug already on another post yields {@code BLOG_SLUG_TAKEN}
 * (409) and nothing is persisted.
 */
public record BlogPostWriteRequest(
        @NotBlank String slug,
        @NotBlank String title,
        @NotBlank String category,
        @NotBlank String excerpt,
        @NotBlank String body,
        String coverImageUrl,
        boolean active,
        Instant publishedAt) {
}
