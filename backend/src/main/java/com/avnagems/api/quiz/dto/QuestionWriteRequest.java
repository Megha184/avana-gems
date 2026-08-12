package com.avnagems.api.quiz.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import java.util.List;

/**
 * Upsert a question and its full set of options ({@code PUT /api/admin/quiz/questions}).
 * A null {@code id} creates; a non-null {@code id} replaces the question and
 * fully replaces its options.
 */
public record QuestionWriteRequest(
        Long id,
        @NotBlank @Size(max = 300) String prompt,
        int sortOrder,
        boolean active,
        @NotEmpty @Valid List<OptionWrite> options) {

    public record OptionWrite(
            @NotBlank @Size(max = 200) String label,
            @NotBlank @Size(max = 64) String resultKey,
            int sortOrder) {
    }
}
