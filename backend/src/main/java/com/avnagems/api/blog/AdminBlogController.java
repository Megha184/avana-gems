package com.avnagems.api.blog;

import com.avnagems.api.blog.dto.AdminBlogPostDto;
import com.avnagems.api.blog.dto.BlogPostWriteRequest;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Admin blog CRUD. Protected by the SecurityConfig
 * {@code /api/admin/**} hasRole(ADMIN) matcher.
 */
@RestController
@RequestMapping("/api/admin/blog")
public class AdminBlogController {

    private final BlogService service;

    public AdminBlogController(BlogService service) {
        this.service = service;
    }

    /** All posts including inactive/drafts, newest first. */
    @GetMapping
    public List<AdminBlogPostDto> list() {
        return service.adminList();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public AdminBlogPostDto create(@Valid @RequestBody BlogPostWriteRequest req) {
        return service.create(req);
    }

    @PutMapping("/{id}")
    public AdminBlogPostDto update(@PathVariable Long id, @Valid @RequestBody BlogPostWriteRequest req) {
        return service.update(id, req);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id) {
        service.delete(id);
    }
}
