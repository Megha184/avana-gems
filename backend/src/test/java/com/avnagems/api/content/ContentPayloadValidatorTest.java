package com.avnagems.api.content;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * RICH_TEXT sanitization (Requirement 5.3) now runs through a jsoup allowlist
 * rather than regexes, so known regex-bypass strings — a handler with no leading
 * whitespace, a {@code javascript:} URI, script/iframe/object/embed/style
 * elements — are all neutralized.
 */
class ContentPayloadValidatorTest {

    private final ContentPayloadValidator validator = new ContentPayloadValidator();
    private final ObjectMapper mapper = new ObjectMapper();

    private String sanitizeViaValidate(String html) {
        JsonNode payload = mapper.createObjectNode().put("html", html);
        JsonNode out = validator.validate(ContentBlockType.RICH_TEXT, payload);
        return out.get("html").asText();
    }

    @Test
    void imgOnerrorWithNoLeadingWhitespaceIsNeutralized() {
        // The regex sanitizer missed handlers wedged against the src value.
        String cleaned = ContentPayloadValidator.sanitizeHtml("<img src=x onerror=alert(1)>");
        assertThat(cleaned).doesNotContain("onerror").doesNotContain("alert(1)");
    }

    @Test
    void javascriptUriIsStripped() {
        String cleaned = ContentPayloadValidator.sanitizeHtml("<a href=\"javascript:alert(1)\">x</a>");
        assertThat(cleaned).doesNotContain("javascript:").doesNotContain("alert(1)");
    }

    @Test
    void scriptAndIframeElementsAreRemoved() {
        String cleaned = ContentPayloadValidator.sanitizeHtml(
                "<p>ok</p><script>steal()</script><iframe src=\"http://evil\"></iframe>");
        assertThat(cleaned).doesNotContain("<script").doesNotContain("steal()")
                .doesNotContain("<iframe");
        assertThat(cleaned).contains("ok");
    }

    @Test
    void objectEmbedAndStyleElementsAreRemoved() {
        String cleaned = ContentPayloadValidator.sanitizeHtml(
                "<object data=\"x\"></object><embed src=\"x\"><style>body{}</style>");
        assertThat(cleaned).doesNotContain("<object").doesNotContain("<embed")
                .doesNotContain("<style");
    }

    @Test
    void safeFormattingSurvivesSanitization() {
        String cleaned = ContentPayloadValidator.sanitizeHtml(
                "<p>Hello <strong>world</strong></p>");
        assertThat(cleaned).contains("<strong>world</strong>");
    }

    @Test
    void validateRichTextStripsBypassPayload() {
        String cleaned = sanitizeViaValidate("<p>safe</p><img src=x onerror=alert(1)>");
        assertThat(cleaned).doesNotContain("onerror").doesNotContain("alert(1)");
        assertThat(cleaned).contains("safe");
    }
}
