package com.avnagems.api.catalog;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CollectionRepository
        extends JpaRepository<com.avnagems.api.catalog.Collection, Long> {

    Optional<com.avnagems.api.catalog.Collection> findBySlug(String slug);

    boolean existsBySlug(String slug);

    List<com.avnagems.api.catalog.Collection> findByActiveTrueOrderBySortOrderAscNameAsc();

    List<com.avnagems.api.catalog.Collection> findBySlugIn(Collection<String> slugs);
}
