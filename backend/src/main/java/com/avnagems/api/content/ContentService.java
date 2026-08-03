package com.avnagems.api.content;

import com.avnagems.api.common.ApiException;
import com.avnagems.api.content.dto.ContentBlockDto;
import com.avnagems.api.content.dto.ContentBlockWriteRequest;
import com.fasterxml.jackson.databind.JsonNode;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ContentService {

    static final String CODE_BLOCK_NOT_FOUND = "CONTENT_BLOCK_NOT_FOUND";

    private final ContentBlockRepository repository;
    private final ContentPayloadValidator validator;

    public ContentService(ContentBlockRepository repository, ContentPayloadValidator validator) {
        this.repository = repository;
        this.validator = validator;
    }

    /**
     * Active content blocks grouped by type. Within each group, blocks are
     * ordered by ascending sort order with ties broken by block key (the
     * repository query orders the flat list; grouping preserves that order).
     * Returns an empty map when no active blocks exist.
     */
    @Transactional(readOnly = true)
    public Map<String, List<ContentBlockDto>> published() {
        return repository.findByActiveTrueOrderBySortOrderAscBlockKeyAsc().stream()
                .collect(Collectors.groupingBy(
                        b -> b.getType().name(),
                        LinkedHashMap::new,
                        Collectors.mapping(ContentService::toDto, Collectors.toList())));
    }

    /**
     * All content blocks including inactive ones (admin view), ordered by
     * ascending sort order with ties broken by block key. (Requirement 5.4)
     */
    @Transactional(readOnly = true)
    public List<ContentBlockDto> listAll() {
        return repository.findAllByOrderBySortOrderAscBlockKeyAsc().stream()
                .map(ContentService::toDto)
                .toList();
    }

    /**
     * Upserts a content block by block key: creates the block when the key is
     * absent, replaces its type, payload, sort order, and active flag when it
     * is present. The payload is validated against the block type (RICH_TEXT
     * html is sanitized) before anything is persisted; validation failures
     * abort with a 400 and no changes. (Requirements 5.3, 5.4, 5.6)
     */
    @Transactional
    public ContentBlockDto upsert(ContentBlockWriteRequest req) {
        JsonNode payload = validator.validate(req.type(), req.payload());
        ContentBlock block = repository.findByBlockKey(req.blockKey())
                .orElseGet(ContentBlock::new);
        block.setBlockKey(req.blockKey());
        block.setType(req.type());
        block.setPayload(payload);
        block.setSortOrder(req.sortOrder());
        block.setActive(req.active());
        block.setUpdatedAt(Instant.now());
        return toDto(repository.save(block));
    }

    /**
     * Deletes the content block with the given block key.
     * (Requirements 5.4, 5.7)
     *
     * @throws ApiException 404 {@code CONTENT_BLOCK_NOT_FOUND} when no block
     *         has that key
     */
    @Transactional
    public void delete(String blockKey) {
        ContentBlock block = repository.findByBlockKey(blockKey)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND,
                        CODE_BLOCK_NOT_FOUND, "No content block with that key"));
        repository.delete(block);
    }

    static ContentBlockDto toDto(ContentBlock b) {
        return new ContentBlockDto(
                b.getId(), b.getBlockKey(), b.getType(), b.getPayload(),
                b.getSortOrder(), b.isActive(), b.getUpdatedAt());
    }
}
