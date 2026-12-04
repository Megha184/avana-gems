package com.avnagems.api.blog;

import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.repository.JpaRepository;

public interface BlogPostRepository extends JpaRepository<BlogPost, Long> {

    Page<BlogPost> findByActiveTrue(Pageable pageable);

    Optional<BlogPost> findBySlugAndActiveTrue(String slug);

    boolean existsBySlug(String slug);

    boolean existsBySlugAndIdNot(String slug, Long id);

    default Iterable<BlogPost> findAllNewestFirst() {
        return findAll(Sort.by(Sort.Direction.DESC, "publishedAt"));
    }
}
