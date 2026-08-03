package com.avnagems.api.content;

import com.avnagems.api.common.ApiException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.util.regex.Pattern;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/**
 * Per-type payload shape validation (Requirement 5.3). Invalid payloads are
 * rejected with a {@code {code, message}} 400 before anything is persisted
 * (Requirement 5.6). RICH_TEXT html is sanitized rather than rejected: script
 * elements, iframe elements, and event-handler (on*) attributes are removed.
 */
@Component
public class ContentPayloadValidator {

    static final String CODE_PAYLOAD_INVALID = "CONTENT_PAYLOAD_INVALID";

    /** Paired script/iframe elements including their content. */
    private static final Pattern PAIRED_ELEMENT = Pattern.compile(
            "<(script|iframe)\\b[^>]*>.*?</\\1\\s*>",
            Pattern.CASE_INSENSITIVE | Pattern.DOTALL);

    /** Stray opening/closing/self-closing script or iframe tags. */
    private static final Pattern STRAY_TAG = Pattern.compile(
            "</?(?:script|iframe)\\b[^>]*>",
            Pattern.CASE_INSENSITIVE);

    /** Event-handler attributes: onclick="...", onload='...', onerror=bare. */
    private static final Pattern EVENT_HANDLER_ATTR = Pattern.compile(
            "\\s+on[a-z0-9_-]+\\s*=\\s*(?:\"[^\"]*\"|'[^']*'|[^\\s>]*)",
            Pattern.CASE_INSENSITIVE);

    /**
     * Validates the payload against the block type and returns the node to
     * persist (sanitized for RICH_TEXT, unchanged otherwise).
     *
     * @throws ApiException 400 {@code CONTENT_PAYLOAD_INVALID} on shape errors
     */
    public JsonNode validate(ContentBlockType type, JsonNode payload) {
        if (payload == null || !payload.isObject()) {
            throw invalid("payload must be a JSON object");
        }
        return switch (type) {
            case TRUST_STRIP -> validateTrustStrip(payload);
            case TESTIMONIAL -> validateTestimonial(payload);
            case FAQ -> validateFaq(payload);
            case RICH_TEXT -> sanitizeRichText(payload);
        };
    }

    private JsonNode validateTrustStrip(JsonNode payload) {
        JsonNode items = payload.get("items");
        if (items == null || !items.isArray()) {
            throw invalid("TRUST_STRIP payload requires an items array");
        }
        for (JsonNode item : items) {
            if (!item.isObject()
                    || !isNonEmptyText(item.get("icon"))
                    || !isNonEmptyText(item.get("label"))) {
                throw invalid("Each TRUST_STRIP item requires a non-empty icon and label");
            }
        }
        return payload;
    }

    private JsonNode validateTestimonial(JsonNode payload) {
        if (!isNonEmptyText(payload.get("author")) || !isNonEmptyText(payload.get("quote"))) {
            throw invalid("TESTIMONIAL payload requires a non-empty author and quote");
        }
        JsonNode rating = payload.get("rating");
        if (rating == null || !rating.isIntegralNumber()
                || rating.asInt() < 1 || rating.asInt() > 5) {
            throw invalid("TESTIMONIAL rating must be an integer between 1 and 5");
        }
        return payload;
    }

    private JsonNode validateFaq(JsonNode payload) {
        if (!isNonEmptyText(payload.get("question")) || !isNonEmptyText(payload.get("answer"))) {
            throw invalid("FAQ payload requires a non-empty question and answer");
        }
        return payload;
    }

    private JsonNode sanitizeRichText(JsonNode payload) {
        JsonNode html = payload.get("html");
        if (html == null || !html.isTextual()) {
            throw invalid("RICH_TEXT payload requires an html string");
        }
        ObjectNode sanitized = payload.deepCopy();
        sanitized.put("html", sanitizeHtml(html.asText()));
        return sanitized;
    }

    /**
     * Removes script/iframe elements and on* attributes. Re-applies the
     * patterns until a fixpoint so removals cannot splice new tags together
     * (e.g. {@code <scr<script>ipt>}).
     */
    static String sanitizeHtml(String html) {
        String current = html;
        String previous;
        do {
            previous = current;
            current = PAIRED_ELEMENT.matcher(current).replaceAll("");
            current = STRAY_TAG.matcher(current).replaceAll("");
            current = EVENT_HANDLER_ATTR.matcher(current).replaceAll("");
        } while (!current.equals(previous));
        return current;
    }

    private static boolean isNonEmptyText(JsonNode node) {
        return node != null && node.isTextual() && !node.asText().isBlank();
    }

    private static ApiException invalid(String message) {
        return new ApiException(HttpStatus.BAD_REQUEST, CODE_PAYLOAD_INVALID, message);
    }
}
