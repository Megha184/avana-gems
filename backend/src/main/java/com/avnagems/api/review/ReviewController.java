package com.avnagems.api.review;

import com.avnagems.api.review.dto.ReviewDto;
import com.avnagems.api.review.dto.ReviewWriteRequest;
import com.avnagems.api.review.dto.ReviewableItemDto;
import jakarta.validation.Valid;
import java.security.Principal;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class ReviewController {

    private final ReviewService service;

    public ReviewController(ReviewService service) {
        this.service = service;
    }

    @PostMapping("/api/reviews")
    @ResponseStatus(HttpStatus.CREATED)
    public ReviewDto create(Principal principal, @Valid @RequestBody ReviewWriteRequest req) {
        return service.create(Long.valueOf(principal.getName()), req);
    }

    /** Public: APPROVED reviews for a product, newest first. */
    @GetMapping("/api/products/{slug}/reviews")
    public List<ReviewDto> listForProduct(@PathVariable String slug) {
        return service.listApprovedForProduct(slug);
    }

    /** Authenticated: delivered/settled order items the customer has not yet reviewed. */
    @GetMapping("/api/reviews/reviewable")
    public List<ReviewableItemDto> reviewable(Principal principal) {
        return service.listReviewable(Long.valueOf(principal.getName()));
    }
}
