package com.avnagems.api.quiz.dto;

/** The scored outcome returned from a submission (and used in the admin view). */
public record ResultDto(
        String resultKey,
        String title,
        String description,
        String ctaLabel,
        String ctaHref,
        String imageUrl) {
}
