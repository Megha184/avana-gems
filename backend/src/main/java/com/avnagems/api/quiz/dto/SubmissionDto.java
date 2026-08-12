package com.avnagems.api.quiz.dto;

import java.time.Instant;

/** A recorded submission for the admin leads/analytics view. */
public record SubmissionDto(
        Long id,
        String resultKey,
        String email,
        Instant createdAt) {
}
