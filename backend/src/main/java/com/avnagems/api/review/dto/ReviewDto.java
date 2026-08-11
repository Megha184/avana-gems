package com.avnagems.api.review.dto;

import com.avnagems.api.review.ReviewStatus;
import java.time.Instant;

public record ReviewDto(
        Long id,
        Long productId,
        Long orderId,
        int rating,
        String title,
        String body,
        ReviewStatus status,
        Instant createdAt) {
}
