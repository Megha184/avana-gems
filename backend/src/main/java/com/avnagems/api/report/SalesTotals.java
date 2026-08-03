package com.avnagems.api.report;

import java.math.BigDecimal;

/**
 * Sales totals over Revenue_Recognized_Orders in a date range (requirement 8.1),
 * with revenue refunded after recognition reported separately (requirement 8.5).
 *
 * @param orderCount        count of revenue-recognized orders in the range
 * @param revenue           sum of GST-inclusive order totals, 2dp
 * @param gstTotal          sum of order GST amounts, 2dp
 * @param averageOrderValue revenue / orderCount, HALF_UP 2dp; 0.00 when orderCount is zero
 * @param refundedCount     count of orders refunded after recognition in the range
 * @param refundedRevenue   sum of GST-inclusive totals of orders refunded after recognition, 2dp
 */
public record SalesTotals(
        long orderCount,
        BigDecimal revenue,
        BigDecimal gstTotal,
        BigDecimal averageOrderValue,
        long refundedCount,
        BigDecimal refundedRevenue) {
}
