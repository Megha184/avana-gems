package com.avnagems.api.report;

import java.math.BigDecimal;

/**
 * COD-versus-prepaid split over Revenue_Recognized_Orders in a date range
 * (requirement 8.4): order count and GST-inclusive revenue per payment mode.
 *
 * @param codOrderCount     recognized COD orders in the range
 * @param codRevenue        GST-inclusive revenue of recognized COD orders, 2dp
 * @param prepaidOrderCount recognized ONLINE orders in the range
 * @param prepaidRevenue    GST-inclusive revenue of recognized ONLINE orders, 2dp
 */
public record PaymentSplit(
        long codOrderCount,
        BigDecimal codRevenue,
        long prepaidOrderCount,
        BigDecimal prepaidRevenue) {
}
