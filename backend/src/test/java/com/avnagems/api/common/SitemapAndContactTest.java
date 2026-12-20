package com.avnagems.api.common;

import com.avnagems.api.content.ContactController;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SitemapAndContactTest {

    @Test
    void sitemapIncludesStaticAndActiveDynamicRoutesWithXmlEscaping() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        when(jdbc.queryForList(contains("FROM products"), eq(String.class)))
                .thenReturn(List.of("rose-quartz-bracelet", "stone&light"));
        when(jdbc.queryForList(contains("FROM collections"), eq(String.class)))
                .thenReturn(List.of("love"));
        when(jdbc.queryForList(contains("FROM blog_posts"), eq(String.class)))
                .thenReturn(List.of("crystal-care"));

        SitemapController controller = new SitemapController(jdbc, "https://avanagems.com/");
        String xml = controller.sitemap();

        assertThat(xml).contains("<loc>https://avanagems.com/</loc>");
        assertThat(xml).contains("<loc>https://avanagems.com/shop</loc>");
        assertThat(xml).contains("<loc>https://avanagems.com/products/rose-quartz-bracelet</loc>");
        assertThat(xml).contains("<loc>https://avanagems.com/products/stone&amp;light</loc>");
        assertThat(xml).contains("<loc>https://avanagems.com/collections/love</loc>");
        assertThat(xml).contains("<loc>https://avanagems.com/journal/crystal-care</loc>");
    }

    @Test
    void contactControllerNormalizesEmailAndPersistsMessage() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        ContactController controller = new ContactController(jdbc);

        Map<String, Object> res = controller.submit(new ContactController.ContactRequest(
                "  Asha  ", "  ASHA@Example.COM ", " #42 ", "  Need sizing help. "));

        assertThat(res.get("received")).isEqualTo(true);
        verify(jdbc).update(
                contains("INSERT INTO contact_messages"),
                eq("Asha"),
                eq("asha@example.com"),
                eq("#42"),
                eq("Need sizing help."));
    }
}
