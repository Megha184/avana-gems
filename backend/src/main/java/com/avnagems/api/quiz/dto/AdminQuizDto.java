package com.avnagems.api.quiz.dto;

import java.util.List;

/**
 * Full admin view of the quiz configuration ({@code GET /api/admin/quiz}) —
 * every question with its options (including the {@code resultKey} mapping and
 * inactive questions) plus every result.
 */
public record AdminQuizDto(
        List<AdminQuestion> questions,
        List<AdminResult> results) {

    public record AdminQuestion(
            Long id,
            String prompt,
            int sortOrder,
            boolean active,
            List<AdminOption> options) {
    }

    public record AdminOption(
            Long id,
            String label,
            String resultKey,
            int sortOrder) {
    }

    public record AdminResult(
            Long id,
            String resultKey,
            String title,
            String description,
            String ctaLabel,
            String ctaHref,
            String imageUrl,
            int sortOrder,
            boolean active) {
    }
}
