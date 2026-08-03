package com.avnagems.api.content;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ContentBlockRepository extends JpaRepository<ContentBlock, Long> {

    List<ContentBlock> findByActiveTrueOrderBySortOrderAscBlockKeyAsc();

    List<ContentBlock> findAllByOrderBySortOrderAscBlockKeyAsc();

    Optional<ContentBlock> findByBlockKey(String blockKey);
}
