package com.avnagems.api.content;

import com.avnagems.api.content.dto.ContentBlockDto;
import java.util.List;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Public published-content endpoint. Unauthenticated access is granted by the
 * SecurityConfig permitAll matcher for GET /api/content/** (task 16.1).
 */
@RestController
@RequestMapping("/api/content")
public class ContentController {

    private final ContentService service;

    public ContentController(ContentService service) {
        this.service = service;
    }

    @GetMapping
    public Map<String, List<ContentBlockDto>> published() {
        return service.published();
    }
}
