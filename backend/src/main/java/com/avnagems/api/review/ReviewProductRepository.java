package com.avnagems.api.review;

import com.avnagems.api.catalog.Product;
import java.math.BigDecimal;
import java.util.Optional;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/**
 * Narrow view over {@link Product} scoped to the review module: resolves a
 * product slug to its id for the public listing, and updates the denormalized
 * rating columns for the recalculator (mirrors the module's
 * ReviewOrderRepository pattern to avoid coupling to the catalog module's
 * repository).
 */
public interface ReviewProductRepository extends Repository<Product, Long> {

    Optional<Product> findBySlugAndActiveTrue(String slug);

    /**
     * Writes the recomputed denormalized aggregates (design LLD-6). Runs in
     * the caller's transaction — the same one as the moderation decision.
     */
    @Modifying
    @Query("""
            UPDATE Product p
            SET p.avgRating = :avgRating, p.reviewCount = :reviewCount
            WHERE p.id = :productId
            """)
    int updateRating(@Param("productId") Long productId,
                     @Param("avgRating") BigDecimal avgRating,
                     @Param("reviewCount") int reviewCount);
}
