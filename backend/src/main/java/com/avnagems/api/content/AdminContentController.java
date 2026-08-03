package com.avnagems.api.content;

import com.avnagems.api.content.dto.ContentBlockDto;
import com.avnagems.api.content.dto.ContentBlockWriteRequest;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Admin content CRUD. Protected by the SecurityConfig
 * {@code /api/admin/**} hasRole(ADMIN) matcher. (Requirement 5.4)
 */
@RestController
@RequestMapping("/api/admin/content")
public class AdminContentController {

    private final ContentService service;

    public AdminContentController(ContentService service) {
        this.service = service;
    }

    /** All blocks including inactive ones. */
    @GetMapping
    public List<ContentBlockDto> listAll() {
        return service.listAll();
    }

    /** Upsert by the block key carried in the request body. */
    @PutMapping
    public ContentBlockDto upsert(@Valid @RequestBody ContentBlockWriteRequest req) {
        return service.upsert(req);
    }

    /** Delete by block key; unknown key yields a {@code {code, message}} 404. */
    @DeleteMapping("/{blockKey}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable String blockKey) {
        service.delete(blockKey);
    }
}
