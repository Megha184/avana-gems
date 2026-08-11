package com.avnagems.api.review;

import java.math.BigDecimal;
import java.math.RoundingMode;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Recomputes a product's denormalized rating aggregates from its APPROVED
 * reviews (design LLD-6): {@code review_count} = count of APPROVED reviews,
 * {@code avg_rating} = their mean rounded HALF_UP to 1 decimal place, or 0.0
 * when none exist.
 *
 * <p>Propagation is MANDATORY: the recompute must run inside the same
 * transaction as the moderation decision that triggered it, so the aggregates
 * can never be observed inconsistent with the APPROVED set (P6).
 */
@Service
public class ProductRatingRecalculator {

    private static final BigDecimal ZERO_RATING = BigDecimal.ZERO.setScale(1);

    private final ReviewRepository reviews;
    private final ReviewProductRepository products;

    public ProductRatingRecalculator(ReviewRepository reviews, ReviewProductRepository products) {
        this.reviews = reviews;
        this.products = products;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void recompute(Long productId) {
        RatingAggregate agg = reviews.aggregateApproved(productId);
        // Exact mean from the integer sum/count — HALF_UP to 1 decimal place.
        BigDecimal avg = agg.approvedCount() == 0
                ? ZERO_RATING
                : BigDecimal.valueOf(agg.ratingSum())
                        .divide(BigDecimal.valueOf(agg.approvedCount()), 1, RoundingMode.HALF_UP);
        products.updateRating(productId, avg, (int) agg.approvedCount());
    }
}
