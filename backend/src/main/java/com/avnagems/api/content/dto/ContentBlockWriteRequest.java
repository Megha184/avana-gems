package com.avnagems.api.content.dto;

import com.avnagems.api.content.ContentBlockType;
import com.fasterxml.jackson.databind.JsonNode;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Admin upsert request. The block key identifies the block: when absent a new
 * block is created, when present the block's payload, sort order, and active
 * flag are replaced. Payload shape is validated per type by
 * {@code ContentPayloadValidator} before persisting.
 */
public record ContentBlockWriteRequest(
        @NotBlank @Size(max = 80) String blockKey,
        @NotNull ContentBlockType type,
        @NotNull JsonNode payload,
        int sortOrder,
        boolean active) {
}
