package com.avnagems.api.review.dto;

import java.time.Instant;

/**
 * An order item from one of the customer's DELIVERED or COD_SETTLED orders
 * that the customer has not yet reviewed. Carries the (orderId, productId)
 * pair needed to submit a review for it.
 */
public record ReviewableItemDto(
        Long orderId,
        Long productId,
        String productSlug,
        String productName,
        String variantLabel,
        String sku,
        Instant orderCreatedAt) {
}
