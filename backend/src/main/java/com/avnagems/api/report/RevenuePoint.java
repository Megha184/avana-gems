package com.avnagems.api.report;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * One point of a revenue-over-time report (requirement 8.2): the sum of
 * GST-inclusive order totals of Revenue_Recognized_Orders recognized within the
 * period starting at {@code periodStart}; 0.00 for periods with no orders.
 *
 * @param periodStart first day (UTC) of the period bucket
 * @param revenue     GST-inclusive revenue recognized in the period, 2dp
 */
public record RevenuePoint(LocalDate periodStart, BigDecimal revenue) {
}
