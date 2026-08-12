package com.avnagems.api.quiz;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface QuizResultRepository extends JpaRepository<QuizResult, Long> {

    List<QuizResult> findAllByOrderBySortOrderAscIdAsc();

    Optional<QuizResult> findByResultKey(String resultKey);
}
