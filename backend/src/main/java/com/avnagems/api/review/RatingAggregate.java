package com.avnagems.api.review;

/**
 * Aggregate over a product's APPROVED reviews (design LLD-6): the review
 * count and the sum of ratings. The sum (rather than a floating-point AVG)
 * lets the recalculator compute the mean with exact HALF_UP rounding.
 */
public record RatingAggregate(long approvedCount, long ratingSum) {
}
