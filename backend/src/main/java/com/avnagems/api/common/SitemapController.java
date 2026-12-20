package com.avnagems.api.common;

import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** Serves a dynamic XML sitemap of all public storefront, catalog, and journal URLs. */
@RestController
public class SitemapController {

    private static final List<String> STATIC_PATHS = List.of(
            "/",
            "/shop",
            "/quiz",
            "/journal",
            "/philosophy",
            "/journey",
            "/shipping-returns",
            "/privacy",
            "/terms",
            "/contact");

    private final JdbcTemplate jdbc;
    private final String baseUrl;

    public SitemapController(
            JdbcTemplate jdbc,
            @Value("${avna.whatsapp.base-url:https://avanagems.com}") String baseUrl) {
        this.jdbc = jdbc;
        this.baseUrl = baseUrl.replaceAll("/+$", "");
    }

    @GetMapping(value = "/sitemap.xml", produces = MediaType.APPLICATION_XML_VALUE)
    public String sitemap() {
        StringBuilder xml = new StringBuilder();
        xml.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n");
        xml.append("<urlset xmlns=\"http://www.sitemaps.org/schemas/sitemap/0.9\">\n");

        for (String path : STATIC_PATHS) {
            appendUrl(xml, baseUrl + path);
        }
        for (String slug : jdbc.queryForList(
                "SELECT slug FROM products WHERE active = TRUE ORDER BY id", String.class)) {
            appendUrl(xml, baseUrl + "/products/" + slug);
        }
        for (String slug : jdbc.queryForList(
                "SELECT slug FROM collections WHERE active = TRUE ORDER BY id", String.class)) {
            appendUrl(xml, baseUrl + "/collections/" + slug);
        }
        for (String slug : jdbc.queryForList(
                "SELECT slug FROM blog_posts WHERE active = TRUE ORDER BY id", String.class)) {
            appendUrl(xml, baseUrl + "/journal/" + slug);
        }

        xml.append("</urlset>\n");
        return xml.toString();
    }

    private static void appendUrl(StringBuilder xml, String url) {
        xml.append("  <url><loc>").append(escapeXml(url)).append("</loc></url>\n");
    }

    private static String escapeXml(String s) {
        return s.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("'", "&apos;");
    }
}
