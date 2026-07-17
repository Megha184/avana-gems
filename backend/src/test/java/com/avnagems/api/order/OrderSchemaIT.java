package com.avnagems.api.order;

import com.avnagems.api.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.assertj.core.api.Assertions.assertThat;

class OrderSchemaIT extends AbstractIntegrationTest {

    @Autowired JdbcTemplate jdbc;

    @Test
    void orderTablesExist() {
        for (String table : new String[]{"addresses", "carts", "cart_items", "orders", "order_items"}) {
            Integer count = jdbc.queryForObject(
                "SELECT count(*) FROM information_schema.tables WHERE table_name = ?",
                Integer.class, table);
            assertThat(count).as(table).isEqualTo(1);
        }
    }

    @Test
    void productsHaveTaxCategory() {
        Integer count = jdbc.queryForObject(
            "SELECT count(*) FROM information_schema.columns "
                + "WHERE table_name = 'products' AND column_name = 'tax_category'",
            Integer.class);
        assertThat(count).isEqualTo(1);
    }
}
