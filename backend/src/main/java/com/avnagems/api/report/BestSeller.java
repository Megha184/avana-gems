package com.avnagems.api.report;

import java.math.BigDecimal;

/**
 * One row of the best-sellers report (requirement 8.3): a product with its
 * total units sold and GST-inclusive revenue among Revenue_Recognized_Orders.
 *
 * @param productId     the product id
 * @param productName   the product name
 * @param totalQuantity total units sold across recognized orders in the range
 * @param totalRevenue  sum of order-line totals (GST-inclusive), 2dp
 */
public record BestSeller(
        long productId,
        String productName,
        long totalQuantity,
        BigDecimal totalRevenue) {
}
