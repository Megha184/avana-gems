package com.avnagems.api.report;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Lightweight first-party page-view ingestion endpoint (public, no PII).
 */
@RestController
@RequestMapping("/api/analytics")
public class AnalyticsController {

    private final JdbcTemplate jdbc;

    public AnalyticsController(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public record VisitRequest(String path, String visitorId) {}

    @PostMapping("/visit")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void recordVisit(@RequestBody VisitRequest req) {
        if (req == null || req.path() == null || req.visitorId() == null) {
            return;
        }
        String path = req.path().trim();
        String visitorId = req.visitorId().trim();
        if (path.isEmpty() || visitorId.isEmpty() || path.startsWith("/admin")) {
            return;
        }
        String cleanPath = path.length() > 255 ? path.substring(0, 255) : path;
        String cleanVisitor = visitorId.length() > 64 ? visitorId.substring(0, 64) : visitorId;
        jdbc.update("INSERT INTO page_views (path, visitor_id) VALUES (?, ?)", cleanPath, cleanVisitor);
    }
}
