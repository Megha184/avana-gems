package com.avnagems.api.review.dto;

import com.avnagems.api.review.ReviewStatus;
import jakarta.validation.constraints.NotNull;

/** Admin moderation decision: APPROVED or REJECTED. */
public record ReviewModerationRequest(@NotNull ReviewStatus decision) {
}
