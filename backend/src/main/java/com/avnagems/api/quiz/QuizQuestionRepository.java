package com.avnagems.api.quiz;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface QuizQuestionRepository extends JpaRepository<QuizQuestion, Long> {

    List<QuizQuestion> findByActiveTrueOrderBySortOrderAscIdAsc();

    List<QuizQuestion> findAllByOrderBySortOrderAscIdAsc();
}
