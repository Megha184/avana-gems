package com.avnagems.api.review;

import com.avnagems.api.catalog.Product;
import com.avnagems.api.common.ApiException;
import com.avnagems.api.common.PageResponse;
import com.avnagems.api.order.OrderStatus;
import com.avnagems.api.review.dto.ReviewDto;
import com.avnagems.api.review.dto.ReviewWriteRequest;
import com.avnagems.api.review.dto.ReviewableItemDto;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ReviewService {

    private static final Set<OrderStatus> ELIGIBLE_ORDER_STATUSES =
            Set.of(OrderStatus.DELIVERED, OrderStatus.COD_SETTLED);

    private static final int DEFAULT_PAGE_SIZE = 20;
    private static final int MAX_PAGE_SIZE = 100;

    private final ReviewRepository repository;
    private final ReviewOrderRepository orderRepository;
    private final ReviewOrderItemRepository orderItemRepository;
    private final ReviewProductRepository productRepository;
    private final ProductRatingRecalculator ratingRecalculator;

    public ReviewService(ReviewRepository repository,
                         ReviewOrderRepository orderRepository,
                         ReviewOrderItemRepository orderItemRepository,
                         ReviewProductRepository productRepository,
                         ProductRatingRecalculator ratingRecalculator) {
        this.repository = repository;
        this.orderRepository = orderRepository;
        this.orderItemRepository = orderItemRepository;
        this.productRepository = productRepository;
        this.ratingRecalculator = ratingRecalculator;
    }

    @Transactional
    public ReviewDto create(Long userId, ReviewWriteRequest req) {
        // Verified purchase: the user owns the referenced order, the order is
        // DELIVERED or COD_SETTLED, and it contains a variant of the product.
        boolean eligible = orderRepository.existsByIdAndUserIdAndStatusIn(
                        req.orderId(), userId, ELIGIBLE_ORDER_STATUSES)
                && orderItemRepository.existsByOrderIdAndVariantProductId(
                        req.orderId(), req.productId());
        if (!eligible) {
            throw new ApiException(HttpStatus.FORBIDDEN, "REVIEW_NOT_ELIGIBLE",
                    "Reviews are allowed only for products from your delivered orders");
        }

        Review review = new Review();
        review.setUserId(userId);
        review.setProductId(req.productId());
        review.setOrderId(req.orderId());
        review.setRating(req.rating());
        review.setTitle(req.title());
        review.setBody(req.body());
        review.setStatus(ReviewStatus.PENDING);

        try {
            // Flush inside the try so uq_review_user_product_order violations
            // surface here rather than at transaction commit.
            return toDto(repository.saveAndFlush(review));
        } catch (DataIntegrityViolationException e) {
            throw new ApiException(HttpStatus.CONFLICT, "REVIEW_DUPLICATE",
                    "You have already reviewed this product for this order");
        }
    }

    /** Public listing: APPROVED reviews for the product, newest first. */
    @Transactional(readOnly = true)
    public List<ReviewDto> listApprovedForProduct(String slug) {
        Product product = productRepository.findBySlugAndActiveTrue(slug)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND,
                        "PRODUCT_NOT_FOUND", "No product with that slug"));
        return repository
                .findByProductIdAndStatusOrderByCreatedAtDescIdDesc(
                        product.getId(), ReviewStatus.APPROVED)
                .stream()
                .map(ReviewService::toDto)
                .toList();
    }

    /**
     * Order items from the user's DELIVERED or COD_SETTLED orders that the
     * user has not yet reviewed.
     */
    @Transactional(readOnly = true)
    public List<ReviewableItemDto> listReviewable(Long userId) {
        return orderItemRepository.findReviewableItems(userId, ELIGIBLE_ORDER_STATUSES);
    }

    /**
     * Admin moderation queue, optionally filtered by status, newest first.
     * Page size defaults to 20 and is capped at 100 (Requirement 4.10).
     */
    @Transactional(readOnly = true)
    public PageResponse<ReviewDto> moderationQueue(ReviewStatus status, int page, int size) {
        Pageable pageable = PageRequest.of(Math.max(0, page), clampSize(size),
                Sort.by(Sort.Direction.DESC, "createdAt", "id"));
        Page<Review> result = status == null
                ? repository.findAll(pageable)
                : repository.findByStatus(status, pageable);
        return PageResponse.of(result.map(ReviewService::toDto));
    }

    /**
     * Admin moderation decision: PENDING → APPROVED or REJECTED, stamping
     * {@code moderated_at}, then recomputing the product's denormalized
     * aggregates within this same transaction (Requirement 4.1, LLD-6).
     */
    @Transactional
    public ReviewDto moderate(Long reviewId, ReviewStatus decision) {
        if (decision != ReviewStatus.APPROVED && decision != ReviewStatus.REJECTED) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "REVIEW_INVALID_DECISION",
                    "Moderation decision must be APPROVED or REJECTED");
        }
        Review review = repository.findById(reviewId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND,
                        "REVIEW_NOT_FOUND", "No review with that id"));
        if (review.getStatus() != ReviewStatus.PENDING) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "REVIEW_ALREADY_MODERATED",
                    "Only PENDING reviews can be moderated");
        }

        review.setStatus(decision);
        review.setModeratedAt(Instant.now());
        // Flush so the aggregate query below observes the new status before
        // the recompute (same transaction as the decision — LLD-6).
        Review saved = repository.saveAndFlush(review);
        ratingRecalculator.recompute(review.getProductId());
        return toDto(saved);
    }

    private static int clampSize(int size) {
        if (size <= 0) return DEFAULT_PAGE_SIZE;
        return Math.min(size, MAX_PAGE_SIZE);
    }

    private static ReviewDto toDto(Review r) {
        return new ReviewDto(r.getId(), r.getProductId(), r.getOrderId(),
                r.getRating(), r.getTitle(), r.getBody(), r.getStatus(), r.getCreatedAt());
    }
}
