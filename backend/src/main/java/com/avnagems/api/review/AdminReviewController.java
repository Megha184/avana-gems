package com.avnagems.api.review;

import com.avnagems.api.common.PageResponse;
import com.avnagems.api.review.dto.ReviewDto;
import com.avnagems.api.review.dto.ReviewModerationRequest;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Admin review moderation. Protected by the SecurityConfig
 * {@code /api/admin/**} hasRole(ADMIN) matcher.
 */
@RestController
@RequestMapping("/api/admin/reviews")
public class AdminReviewController {

    private final ReviewService service;

    public AdminReviewController(ReviewService service) {
        this.service = service;
    }

    /**
     * Moderation queue, optionally filtered by status (PENDING/APPROVED/
     * REJECTED), paginated with a default page size of 20 and a max of 100.
     */
    @GetMapping
    public PageResponse<ReviewDto> queue(
            @RequestParam(required = false) ReviewStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "0") int size) {
        return service.moderationQueue(status, page, size);
    }

    /** Approve or reject a PENDING review; recomputes product aggregates. */
    @PostMapping("/{id}/moderate")
    public ReviewDto moderate(@PathVariable Long id,
                              @Valid @RequestBody ReviewModerationRequest req) {
        return service.moderate(id, req.decision());
    }
}
