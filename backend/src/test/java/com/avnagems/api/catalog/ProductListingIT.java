package com.avnagems.api.catalog;

import com.avnagems.api.AbstractIntegrationTest;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import static org.assertj.core.api.Assertions.assertThat;

class ProductListingIT extends AbstractIntegrationTest {

    @Autowired TestRestTemplate rest;
    @Autowired ProductRepository products;
    @Autowired CollectionRepository collections;

    private Product make(String slug, String sku, String selling, int stock, boolean active) {
        Product p = new Product();
        p.setName("P " + slug);
        p.setSlug(slug);
        p.setActive(active);
        ProductVariant v = new ProductVariant();
        v.setLabel("std");
        v.setMrp(new BigDecimal(selling).add(new BigDecimal("200")));
        v.setSellingPrice(new BigDecimal(selling));
        v.setStockQty(stock);
        v.setSku(sku);
        p.addVariant(v);
        p.recomputeDenormalized();
        return p;
    }

    @BeforeEach
    void seed() {
        products.deleteAll();
        collections.deleteAll();
        Collection love = new Collection();
        love.setName("Love"); love.setSlug("love");
        love.setCollectionType(CollectionType.PURPOSE); love.setSortOrder(1);
        collections.save(love);

        Product cheap = make("cheap", "C-1", "500", 3, true);
        cheap.getCollections().add(love);
        Product mid = make("mid", "M-1", "1500", 0, true);   // sold out
        Product dear = make("dear", "D-1", "3000", 2, true);
        Product hidden = make("hidden", "H-1", "900", 5, false); // inactive
        products.saveAll(List.of(cheap, mid, dear, hidden));
    }

    @Test
    void listsOnlyActiveProductsWithPageMetadata() {
        ResponseEntity<Map> res = rest.getForEntity("/api/products", Map.class);
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(res.getBody().get("totalElements")).isEqualTo(3); // hidden excluded
        List<Map> content = (List<Map>) res.getBody().get("content");
        assertThat(content).extracting(m -> m.get("slug"))
                .doesNotContain("hidden");
    }

    @Test
    void sortsByPriceAscending() {
        ResponseEntity<Map> res = rest.getForEntity("/api/products?sort=price_asc", Map.class);
        List<Map> content = (List<Map>) res.getBody().get("content");
        assertThat(content).extracting(m -> m.get("slug"))
                .containsExactly("cheap", "mid", "dear");
    }

    @Test
    void filtersByCollectionAndPriceAndStock() {
        assertThat(((List<?>) rest.getForEntity(
                "/api/products?collection=love", Map.class).getBody().get("content")))
                .hasSize(1);
        assertThat(rest.getForEntity(
                "/api/products?maxPrice=1000", Map.class).getBody().get("totalElements"))
                .isEqualTo(1); // only cheap
        assertThat(rest.getForEntity(
                "/api/products?inStock=true", Map.class).getBody().get("totalElements"))
                .isEqualTo(2); // mid is sold out
    }

    @Test
    void unknownCollectionReturns404() {
        ResponseEntity<Map> res = rest.getForEntity("/api/products?collection=ghost", Map.class);
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(res.getBody().get("code")).isEqualTo("COLLECTION_NOT_FOUND");
    }
}
