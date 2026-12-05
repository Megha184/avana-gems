package com.avnagems.api.quiz;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.when;

import com.avnagems.api.common.ApiException;
import com.avnagems.api.quiz.dto.ResultDto;
import com.avnagems.api.quiz.dto.SubmitRequest;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class QuizServiceTest {

    @Mock QuizQuestionRepository questionRepository;
    @Mock QuizOptionRepository optionRepository;
    @Mock QuizResultRepository resultRepository;
    @Mock QuizSubmissionRepository submissionRepository;

    private QuizService service() {
        return new QuizService(questionRepository, optionRepository, resultRepository,
                submissionRepository, new ObjectMapper());
    }

    private static QuizOption option(long id, long questionId, String resultKey) {
        QuizOption o = new QuizOption();
        o.setId(id);
        o.setQuestionId(questionId);
        o.setResultKey(resultKey);
        o.setLabel("opt " + id);
        return o;
    }

    private static QuizResult result(long id, String key, int sortOrder) {
        QuizResult r = new QuizResult();
        r.setId(id);
        r.setResultKey(key);
        r.setTitle(key + " title");
        r.setDescription("desc");
        r.setSortOrder(sortOrder);
        r.setActive(true);
        return r;
    }

    @Test
    void picksHighestTalliedResult() {
        when(optionRepository.findAllById(anyList())).thenReturn(List.of(
                option(10, 1, "A"), option(11, 2, "A"), option(12, 3, "B")));
        when(resultRepository.findAllByOrderBySortOrderAscIdAsc())
                .thenReturn(List.of(result(1, "A", 1), result(2, "B", 2)));

        ResultDto out = service().submit(new SubmitRequest(List.of(
                new SubmitRequest.Answer(1L, 10L),
                new SubmitRequest.Answer(2L, 11L),
                new SubmitRequest.Answer(3L, 12L)), null));

        assertThat(out.resultKey()).isEqualTo("A");
    }

    @Test
    void breaksTieByResultSortOrder() {
        when(optionRepository.findAllById(anyList())).thenReturn(List.of(
                option(10, 1, "A"), option(11, 2, "B")));
        when(resultRepository.findAllByOrderBySortOrderAscIdAsc())
                .thenReturn(List.of(result(2, "B", 1), result(1, "A", 2)));

        ResultDto out = service().submit(new SubmitRequest(List.of(
                new SubmitRequest.Answer(1L, 10L),
                new SubmitRequest.Answer(2L, 11L)), null));

        // A and B each score 1; B has the lower sort order, so it wins.
        assertThat(out.resultKey()).isEqualTo("B");
    }

    @Test
    void rejectsOptionQuestionMismatch() {
        when(optionRepository.findAllById(anyList()))
                .thenReturn(List.of(option(10, 1, "A")));

        assertThatThrownBy(() -> service().submit(new SubmitRequest(
                List.of(new SubmitRequest.Answer(99L, 10L)), null)))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("mismatched");
    }
}
