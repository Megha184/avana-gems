package com.avnagems.api.blog.dto;

import java.time.Instant;

/** Admin read view of a blog post, including inactive posts and the active flag. */
public record AdminBlogPostDto(
        Long id,
        String slug,
        String title,
        String category,
        String excerpt,
        String body,
        String coverImageUrl,
        boolean active,
        Instant publishedAt,
        Instant createdAt) {
}
