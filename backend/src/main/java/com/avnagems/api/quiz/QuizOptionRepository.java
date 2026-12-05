package com.avnagems.api.quiz;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface QuizOptionRepository extends JpaRepository<QuizOption, Long> {

    List<QuizOption> findByQuestionIdInOrderByQuestionIdAscSortOrderAscIdAsc(List<Long> questionIds);

    List<QuizOption> findByQuestionIdOrderBySortOrderAscIdAsc(Long questionId);

    void deleteByQuestionId(Long questionId);
}
