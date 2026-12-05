package com.avnagems.api.quiz.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.util.List;

/**
 * Quiz submission body for {@code POST /api/quiz/submit}. Email is optional
 * (lead capture); when present it must be a valid address.
 */
public record SubmitRequest(
        @NotEmpty @Valid List<Answer> answers,
        @Email String email) {

    public record Answer(
            @NotNull Long questionId,
            @NotNull Long optionId) {
    }
}
