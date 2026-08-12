package com.avnagems.api.quiz;

import com.avnagems.api.quiz.dto.AdminQuizDto;
import com.avnagems.api.quiz.dto.QuestionWriteRequest;
import com.avnagems.api.quiz.dto.ResultWriteRequest;
import com.avnagems.api.quiz.dto.SubmissionDto;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Admin quiz configuration + leads. Protected by the SecurityConfig
 * {@code /api/admin/**} hasRole(ADMIN) matcher.
 */
@RestController
@RequestMapping("/api/admin/quiz")
public class AdminQuizController {

    private final QuizService service;

    public AdminQuizController(QuizService service) {
        this.service = service;
    }

    /** Full config: all questions (with options + mapping) and all results. */
    @GetMapping
    public AdminQuizDto config() {
        return service.adminQuiz();
    }

    @PutMapping("/questions")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void upsertQuestion(@Valid @RequestBody QuestionWriteRequest req) {
        service.upsertQuestion(req);
    }

    @DeleteMapping("/questions/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteQuestion(@PathVariable Long id) {
        service.deleteQuestion(id);
    }

    @PutMapping("/results")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void upsertResult(@Valid @RequestBody ResultWriteRequest req) {
        service.upsertResult(req);
    }

    @DeleteMapping("/results/{resultKey}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteResult(@PathVariable String resultKey) {
        service.deleteResult(resultKey);
    }

    /** Recent submissions for leads/analytics (default 50, max 200). */
    @GetMapping("/submissions")
    public List<SubmissionDto> submissions(@RequestParam(defaultValue = "50") int limit) {
        return service.recentSubmissions(limit);
    }
}
