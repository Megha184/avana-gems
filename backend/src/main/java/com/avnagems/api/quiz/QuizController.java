package com.avnagems.api.quiz;

import com.avnagems.api.quiz.dto.QuizDto;
import com.avnagems.api.quiz.dto.ResultDto;
import com.avnagems.api.quiz.dto.SubmitRequest;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Public quiz endpoints. Unauthenticated access is granted by the SecurityConfig
 * permitAll matchers for {@code GET /api/quiz} and {@code POST /api/quiz/submit}.
 */
@RestController
@RequestMapping("/api/quiz")
public class QuizController {

    private final QuizService service;

    public QuizController(QuizService service) {
        this.service = service;
    }

    /** The active quiz (questions + options), without the scoring mapping. */
    @GetMapping
    public QuizDto quiz() {
        return service.publicQuiz();
    }

    /** Scores the submitted answers, records the submission, and returns the result. */
    @PostMapping("/submit")
    public ResultDto submit(@Valid @RequestBody SubmitRequest req) {
        return service.submit(req);
    }
}
