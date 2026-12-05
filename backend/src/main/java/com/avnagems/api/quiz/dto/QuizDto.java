package com.avnagems.api.quiz.dto;

import java.util.List;

/**
 * Public quiz shape returned by {@code GET /api/quiz}. Deliberately omits each
 * option's {@code resultKey} so the scoring mapping is not exposed to clients.
 */
public record QuizDto(List<Question> questions) {

    public record Question(Long id, String prompt, List<Option> options) {
    }

    public record Option(Long id, String label) {
    }
}
