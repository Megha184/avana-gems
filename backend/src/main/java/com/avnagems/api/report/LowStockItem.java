package com.avnagems.api.report;

/** Active product variant with low inventory (stock <= threshold). */
public record LowStockItem(
        long productId,
        String productName,
        String productSlug,
        String sku,
        String variantLabel,
        int stockQty) {
}
