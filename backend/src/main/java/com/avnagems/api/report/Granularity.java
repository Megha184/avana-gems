package com.avnagems.api.report;

/** Period granularity for revenue-over-time reports (requirement 8.2). */
public enum Granularity {
    DAY("day"),
    WEEK("week"),
    MONTH("month");

    private final String dateTruncField;

    Granularity(String dateTruncField) {
        this.dateTruncField = dateTruncField;
    }

    /** The Postgres {@code date_trunc} field name for this granularity. */
    public String dateTruncField() {
        return dateTruncField;
    }
}
