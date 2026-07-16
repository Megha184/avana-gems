package com.avnagems.api.catalog;

import com.avnagems.api.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;

@ActiveProfiles("dev")
@Transactional
class DevCatalogSeederIT extends AbstractIntegrationTest {

    @Autowired ProductRepository products;
    @Autowired CollectionRepository collections;

    @Test
    void seederPopulatesCatalogUnderDevProfile() {
        assertThat(products.count()).isGreaterThanOrEqualTo(3);
        assertThat(collections.findByActiveTrueOrderBySortOrderAscNameAsc()).isNotEmpty();
        // every seeded product has at least one variant and correct denormalized price
        products.findAll().forEach(p -> {
            assertThat(p.getVariants()).isNotEmpty();
            assertThat(p.getMinPrice()).isPositive();
        });
    }
}
