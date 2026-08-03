package com.avnagems.api.review;

import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ReviewRepository extends JpaRepository<Review, Long> {

    List<Review> findByProductIdAndStatusOrderByCreatedAtDescIdDesc(Long productId, ReviewStatus status);

    /** Admin moderation queue filtered to a single status. */
    Page<Review> findByStatus(ReviewStatus status, Pageable pageable);

    /**
     * Count and rating sum over the product's APPROVED reviews only
     * (design LLD-6). COALESCE keeps the sum at 0 when no rows match.
     */
    @Query("""
            SELECT new com.avnagems.api.review.RatingAggregate(
                COUNT(r), COALESCE(SUM(r.rating), 0))
            FROM Review r
            WHERE r.productId = :productId
              AND r.status = com.avnagems.api.review.ReviewStatus.APPROVED
            """)
    RatingAggregate aggregateApproved(@Param("productId") Long productId);
}
