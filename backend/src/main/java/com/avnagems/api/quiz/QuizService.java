package com.avnagems.api.quiz;

import com.avnagems.api.common.ApiException;
import com.avnagems.api.quiz.dto.AdminQuizDto;
import com.avnagems.api.quiz.dto.QuestionWriteRequest;
import com.avnagems.api.quiz.dto.QuizDto;
import com.avnagems.api.quiz.dto.ResultDto;
import com.avnagems.api.quiz.dto.ResultWriteRequest;
import com.avnagems.api.quiz.dto.SubmissionDto;
import com.avnagems.api.quiz.dto.SubmitRequest;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Quiz configuration reads, scored submission, and admin CRUD.
 *
 * <p>Scoring is a tag tally: each selected option votes for one
 * {@code resultKey}; the winning result is the highest-voted key, ties broken
 * by ascending result {@code sortOrder} (the {@link #score} pass walks results
 * in that order and keeps a strict-greater-than best, so the first — lowest
 * sort order — wins a tie).</p>
 */
@Service
public class QuizService {

    static final String INVALID_ANSWER = "QUIZ_INVALID_ANSWER";
    static final String RESULT_NOT_FOUND = "QUIZ_RESULT_NOT_FOUND";
    static final String QUESTION_NOT_FOUND = "QUIZ_QUESTION_NOT_FOUND";
    static final String MISCONFIGURED = "QUIZ_MISCONFIGURED";

    private static final int MAX_SUBMISSIONS_PAGE = 200;

    private final QuizQuestionRepository questionRepository;
    private final QuizOptionRepository optionRepository;
    private final QuizResultRepository resultRepository;
    private final QuizSubmissionRepository submissionRepository;
    private final ObjectMapper objectMapper;

    public QuizService(QuizQuestionRepository questionRepository,
                       QuizOptionRepository optionRepository,
                       QuizResultRepository resultRepository,
                       QuizSubmissionRepository submissionRepository,
                       ObjectMapper objectMapper) {
        this.questionRepository = questionRepository;
        this.optionRepository = optionRepository;
        this.resultRepository = resultRepository;
        this.submissionRepository = submissionRepository;
        this.objectMapper = objectMapper;
    }

    // ------------------------------------------------------------------
    // Public reads + submission
    // ------------------------------------------------------------------

    /** Active questions (ordered) with their options, minus the scoring mapping. */
    @Transactional(readOnly = true)
    public QuizDto publicQuiz() {
        List<QuizQuestion> questions = questionRepository.findByActiveTrueOrderBySortOrderAscIdAsc();
        if (questions.isEmpty()) {
            return new QuizDto(List.of());
        }
        Map<Long, List<QuizOption>> byQuestion = optionsByQuestion(
                questions.stream().map(QuizQuestion::getId).toList());

        List<QuizDto.Question> out = questions.stream()
                .map(q -> new QuizDto.Question(
                        q.getId(),
                        q.getPrompt(),
                        byQuestion.getOrDefault(q.getId(), List.of()).stream()
                                .map(o -> new QuizDto.Option(o.getId(), o.getLabel()))
                                .toList()))
                .toList();
        return new QuizDto(out);
    }

    /**
     * Scores a submission and records it. Every submitted option must exist and
     * belong to the question it is paired with; otherwise a 400 is raised and
     * nothing is persisted.
     *
     * @throws ApiException {@code QUIZ_INVALID_ANSWER} (400) for an unknown
     *         option id or an option/question mismatch;
     *         {@code QUIZ_MISCONFIGURED} (500) when no active result matches the
     *         winning key (dangling option mapping)
     */
    @Transactional
    public ResultDto submit(SubmitRequest req) {
        List<Long> optionIds = req.answers().stream()
                .map(SubmitRequest.Answer::optionId)
                .toList();
        Map<Long, QuizOption> options = optionRepository.findAllById(optionIds).stream()
                .collect(Collectors.toMap(QuizOption::getId, o -> o));

        Map<String, Integer> tally = new HashMap<>();
        for (SubmitRequest.Answer answer : req.answers()) {
            QuizOption option = options.get(answer.optionId());
            if (option == null || !option.getQuestionId().equals(answer.questionId())) {
                throw new ApiException(HttpStatus.BAD_REQUEST, INVALID_ANSWER,
                        "Answer references an unknown or mismatched option");
            }
            tally.merge(option.getResultKey(), 1, Integer::sum);
        }

        QuizResult winner = score(tally);
        recordSubmission(winner.getResultKey(), req);
        return toResultDto(winner);
    }

    /**
     * Picks the winning result: walk results in ascending sort order and keep a
     * strict-greater best so the lowest-sort-order result wins ties. Results
     * with zero votes can win only when no voted key maps to a known result, in
     * which case the configuration is broken and a 500 is raised.
     */
    private QuizResult score(Map<String, Integer> tally) {
        List<QuizResult> results = resultRepository.findAllByOrderBySortOrderAscIdAsc().stream()
                .filter(QuizResult::isActive)
                .toList();
        QuizResult best = null;
        int bestVotes = -1;
        for (QuizResult r : results) {
            int votes = tally.getOrDefault(r.getResultKey(), 0);
            if (votes > bestVotes) {
                bestVotes = votes;
                best = r;
            }
        }
        if (best == null || bestVotes <= 0) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, MISCONFIGURED,
                    "No active result matches the submitted answers");
        }
        return best;
    }

    private void recordSubmission(String resultKey, SubmitRequest req) {
        QuizSubmission submission = new QuizSubmission();
        submission.setResultKey(resultKey);
        submission.setEmail(req.email() == null || req.email().isBlank() ? null : req.email().trim());
        submission.setAnswers(objectMapper.valueToTree(req.answers()));
        submission.setCreatedAt(Instant.now());
        submissionRepository.save(submission);
    }

    // ------------------------------------------------------------------
    // Admin
    // ------------------------------------------------------------------

    @Transactional(readOnly = true)
    public AdminQuizDto adminQuiz() {
        List<QuizQuestion> questions = questionRepository.findAllByOrderBySortOrderAscIdAsc();
        Map<Long, List<QuizOption>> byQuestion = questions.isEmpty()
                ? Map.of()
                : optionsByQuestion(questions.stream().map(QuizQuestion::getId).toList());

        List<AdminQuizDto.AdminQuestion> qOut = questions.stream()
                .map(q -> new AdminQuizDto.AdminQuestion(
                        q.getId(), q.getPrompt(), q.getSortOrder(), q.isActive(),
                        byQuestion.getOrDefault(q.getId(), List.of()).stream()
                                .map(o -> new AdminQuizDto.AdminOption(
                                        o.getId(), o.getLabel(), o.getResultKey(), o.getSortOrder()))
                                .toList()))
                .toList();

        List<AdminQuizDto.AdminResult> rOut = resultRepository.findAllByOrderBySortOrderAscIdAsc().stream()
                .map(r -> new AdminQuizDto.AdminResult(
                        r.getId(), r.getResultKey(), r.getTitle(), r.getDescription(),
                        r.getCtaLabel(), r.getCtaHref(), r.getImageUrl(), r.getSortOrder(), r.isActive()))
                .toList();

        return new AdminQuizDto(qOut, rOut);
    }

    /** Creates (null id) or replaces a question, fully replacing its option set. */
    @Transactional
    public void upsertQuestion(QuestionWriteRequest req) {
        QuizQuestion question;
        if (req.id() != null) {
            question = questionRepository.findById(req.id())
                    .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, QUESTION_NOT_FOUND,
                            "No quiz question with that id"));
        } else {
            question = new QuizQuestion();
        }
        question.setPrompt(req.prompt());
        question.setSortOrder(req.sortOrder());
        question.setActive(req.active());
        question.setUpdatedAt(Instant.now());
        QuizQuestion saved = questionRepository.save(question);

        if (saved.getId() != null) {
            optionRepository.deleteByQuestionId(saved.getId());
        }
        List<QuizOption> fresh = new ArrayList<>();
        for (QuestionWriteRequest.OptionWrite o : req.options()) {
            QuizOption opt = new QuizOption();
            opt.setQuestionId(saved.getId());
            opt.setLabel(o.label());
            opt.setResultKey(o.resultKey());
            opt.setSortOrder(o.sortOrder());
            fresh.add(opt);
        }
        optionRepository.saveAll(fresh);
    }

    /** Deletes a question; its options cascade via the FK ON DELETE CASCADE. */
    @Transactional
    public void deleteQuestion(Long id) {
        QuizQuestion question = questionRepository.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, QUESTION_NOT_FOUND,
                        "No quiz question with that id"));
        questionRepository.delete(question);
    }

    /** Upserts a result by {@code resultKey}. */
    @Transactional
    public void upsertResult(ResultWriteRequest req) {
        QuizResult result = resultRepository.findByResultKey(req.resultKey())
                .orElseGet(QuizResult::new);
        result.setResultKey(req.resultKey());
        result.setTitle(req.title());
        result.setDescription(req.description());
        result.setCtaLabel(req.ctaLabel());
        result.setCtaHref(req.ctaHref());
        result.setImageUrl(req.imageUrl());
        result.setSortOrder(req.sortOrder());
        result.setActive(req.active());
        result.setUpdatedAt(Instant.now());
        resultRepository.save(result);
    }

    @Transactional
    public void deleteResult(String resultKey) {
        QuizResult result = resultRepository.findByResultKey(resultKey)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, RESULT_NOT_FOUND,
                        "No quiz result with that key"));
        resultRepository.delete(result);
    }

    @Transactional(readOnly = true)
    public List<SubmissionDto> recentSubmissions(int limit) {
        int capped = Math.max(1, Math.min(limit, MAX_SUBMISSIONS_PAGE));
        return submissionRepository.findAllByOrderByCreatedAtDesc(PageRequest.of(0, capped)).stream()
                .map(s -> new SubmissionDto(s.getId(), s.getResultKey(), s.getEmail(), s.getCreatedAt()))
                .toList();
    }

    // ------------------------------------------------------------------
    // Helpers
    // ------------------------------------------------------------------

    private Map<Long, List<QuizOption>> optionsByQuestion(List<Long> questionIds) {
        return optionRepository
                .findByQuestionIdInOrderByQuestionIdAscSortOrderAscIdAsc(questionIds).stream()
                .collect(Collectors.groupingBy(QuizOption::getQuestionId));
    }

    private ResultDto toResultDto(QuizResult r) {
        return new ResultDto(r.getResultKey(), r.getTitle(), r.getDescription(),
                r.getCtaLabel(), r.getCtaHref(), r.getImageUrl());
    }
}
