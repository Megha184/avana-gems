package com.avnagems.api.report;

import java.util.List;

/** Visitor & page-view summary for a date range. */
public record VisitorStats(
        long totalViews,
        long uniqueVisitors,
        long todayViews,
        List<TopPage> topPages) {

    public record TopPage(String path, long views) {}
}
