package com.avnagems.api.blog;

import com.avnagems.api.blog.dto.AdminBlogPostDto;
import com.avnagems.api.blog.dto.BlogPostDetailDto;
import com.avnagems.api.blog.dto.BlogPostSummaryDto;
import com.avnagems.api.blog.dto.BlogPostWriteRequest;
import com.avnagems.api.common.ApiException;
import com.avnagems.api.common.PageResponse;
import java.time.Instant;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class BlogService {

    static final String CODE_NOT_FOUND = "BLOG_POST_NOT_FOUND";
    static final String CODE_SLUG_TAKEN = "BLOG_SLUG_TAKEN";

    private static final int MAX_PAGE_SIZE = 48;
    private static final int DEFAULT_PAGE_SIZE = 12;

    private final BlogPostRepository repository;

    public BlogService(BlogPostRepository repository) {
        this.repository = repository;
    }

    @Transactional(readOnly = true)
    public PageResponse<BlogPostSummaryDto> list(int page, int size) {
        Pageable pageable = PageRequest.of(Math.max(0, page), clampSize(size),
                Sort.by(Sort.Direction.DESC, "publishedAt"));
        Page<BlogPost> result = repository.findByActiveTrue(pageable);
        return PageResponse.of(result.map(BlogService::toSummary));
    }

    @Transactional(readOnly = true)
    public BlogPostDetailDto get(String slug) {
        BlogPost post = repository.findBySlugAndActiveTrue(slug)
                .orElseThrow(BlogService::notFound);
        return toDetail(post);
    }

    // ---------------------------------------------------------------
    // Admin CRUD
    // ---------------------------------------------------------------

    @Transactional(readOnly = true)
    public List<AdminBlogPostDto> adminList() {
        List<AdminBlogPostDto> out = new java.util.ArrayList<>();
        repository.findAllNewestFirst().forEach(p -> out.add(toAdminDto(p)));
        return out;
    }

    @Transactional
    public AdminBlogPostDto create(BlogPostWriteRequest req) {
        if (repository.existsBySlug(req.slug())) {
            throw slugTaken(req.slug());
        }
        BlogPost post = new BlogPost();
        apply(post, req);
        return toAdminDto(repository.save(post));
    }

    @Transactional
    public AdminBlogPostDto update(Long id, BlogPostWriteRequest req) {
        BlogPost post = repository.findById(id).orElseThrow(BlogService::notFound);
        if (repository.existsBySlugAndIdNot(req.slug(), id)) {
            throw slugTaken(req.slug());
        }
        apply(post, req);
        return toAdminDto(repository.save(post));
    }

    @Transactional
    public void delete(Long id) {
        if (!repository.existsById(id)) {
            throw notFound();
        }
        repository.deleteById(id);
    }

    private static void apply(BlogPost post, BlogPostWriteRequest req) {
        post.setSlug(req.slug());
        post.setTitle(req.title());
        post.setCategory(req.category());
        post.setExcerpt(req.excerpt());
        post.setBody(req.body());
        post.setCoverImageUrl(req.coverImageUrl());
        post.setActive(req.active());
        post.setPublishedAt(req.publishedAt() != null ? req.publishedAt() : Instant.now());
    }

    private static BlogPostSummaryDto toSummary(BlogPost p) {
        return new BlogPostSummaryDto(p.getId(), p.getSlug(), p.getTitle(), p.getCategory(),
                p.getExcerpt(), p.getCoverImageUrl(), p.getPublishedAt());
    }

    private static BlogPostDetailDto toDetail(BlogPost p) {
        return new BlogPostDetailDto(p.getId(), p.getSlug(), p.getTitle(), p.getCategory(),
                p.getExcerpt(), p.getBody(), p.getCoverImageUrl(), p.getPublishedAt());
    }

    private static AdminBlogPostDto toAdminDto(BlogPost p) {
        return new AdminBlogPostDto(p.getId(), p.getSlug(), p.getTitle(), p.getCategory(),
                p.getExcerpt(), p.getBody(), p.getCoverImageUrl(), p.isActive(),
                p.getPublishedAt(), p.getCreatedAt());
    }

    private int clampSize(int size) {
        if (size <= 0) return DEFAULT_PAGE_SIZE;
        return Math.min(size, MAX_PAGE_SIZE);
    }

    private static ApiException notFound() {
        return new ApiException(HttpStatus.NOT_FOUND, CODE_NOT_FOUND, "No blog post with that id/slug");
    }

    private static ApiException slugTaken(String slug) {
        return new ApiException(HttpStatus.CONFLICT, CODE_SLUG_TAKEN, "Slug already in use: " + slug);
    }
}
