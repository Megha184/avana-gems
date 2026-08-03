package com.avnagems.api.content.dto;

import com.avnagems.api.content.ContentBlockType;
import com.fasterxml.jackson.databind.JsonNode;
import java.time.Instant;

public record ContentBlockDto(
        Long id,
        String blockKey,
        ContentBlockType type,
        JsonNode payload,
        int sortOrder,
        boolean active,
        Instant updatedAt) {
}
