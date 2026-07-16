package com.avnagems.api.catalog;

import com.avnagems.api.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.assertj.core.api.Assertions.assertThat;

class CatalogSchemaIT extends AbstractIntegrationTest {

    @Autowired JdbcTemplate jdbc;

    private int tableCount(String table) {
        return jdbc.queryForObject(
                "SELECT count(*) FROM information_schema.tables WHERE table_name = ?",
                Integer.class, table);
    }

    @Test
    void catalogTablesExist() {
        assertThat(tableCount("collections")).isEqualTo(1);
        assertThat(tableCount("products")).isEqualTo(1);
        assertThat(tableCount("product_variants")).isEqualTo(1);
        assertThat(tableCount("product_images")).isEqualTo(1);
        assertThat(tableCount("product_collections")).isEqualTo(1);
    }

    @Test
    void productsHaveDenormalizedReadColumns() {
        Integer count = jdbc.queryForObject("""
            SELECT count(*) FROM information_schema.columns
            WHERE table_name = 'products'
              AND column_name IN ('min_price','max_discount_percent','total_stock',
                                  'avg_rating','review_count','slug','active')
            """, Integer.class);
        assertThat(count).isEqualTo(7);
    }

    @Test
    void variantSkuIsUnique() {
        Integer count = jdbc.queryForObject("""
            SELECT count(*) FROM information_schema.table_constraints
            WHERE table_name = 'product_variants' AND constraint_type = 'UNIQUE'
            """, Integer.class);
        assertThat(count).isGreaterThanOrEqualTo(1);
    }
}
