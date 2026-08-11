package com.avnagems.api.content;

/**
 * Matches the CHECK constraint on content_blocks.type (V7 migration).
 */
public enum ContentBlockType {
    TRUST_STRIP,
    TESTIMONIAL,
    FAQ,
    RICH_TEXT
}
