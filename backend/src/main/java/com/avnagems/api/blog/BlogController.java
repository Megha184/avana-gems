package com.avnagems.api.blog;

import com.avnagems.api.blog.dto.BlogPostDetailDto;
import com.avnagems.api.blog.dto.BlogPostSummaryDto;
import com.avnagems.api.common.PageResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Public journal/blog reads. */
@RestController
public class BlogController {

    private final BlogService service;

    public BlogController(BlogService service) {
        this.service = service;
    }

    @GetMapping("/api/blog")
    public PageResponse<BlogPostSummaryDto> list(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "12") int size) {
        return service.list(page, size);
    }

    @GetMapping("/api/blog/{slug}")
    public BlogPostDetailDto get(@PathVariable String slug) {
        return service.get(slug);
    }
}
