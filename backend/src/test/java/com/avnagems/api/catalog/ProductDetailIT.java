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

class ProductDetailIT extends AbstractIntegrationTest {

    @Autowired TestRestTemplate rest;
    @Autowired ProductRepository products;
    @Autowired CollectionRepository collections;

    private Product make(String slug, String sku, boolean active) {
        Product p = new Product();
        p.setName("P " + slug);
        p.setSlug(slug);
        p.setDescription("desc " + slug);
        p.setActive(active);
        ProductVariant v = new ProductVariant();
        v.setLabel("std"); v.setMrp(new BigDecimal("1000"));
        v.setSellingPrice(new BigDecimal("800")); v.setStockQty(4); v.setSku(sku);
        p.addVariant(v);
        ProductImage img = new ProductImage(); img.setUrl(slug + ".jpg"); img.setSortOrder(0);
        p.addImage(img);
        p.recomputeDenormalized();
        return p;
    }

    @BeforeEach
    void seed() {
        products.deleteAll();
        collections.deleteAll();
        Collection calm = new Collection();
        calm.setName("Calm"); calm.setSlug("calm");
        calm.setCollectionType(CollectionType.PURPOSE); calm.setSortOrder(1);
        collections.save(calm);

        Product main = make("main", "MAIN-1", true);
        main.getCollections().add(calm);
        Product sibling = make("sibling", "SIB-1", true);
        sibling.getCollections().add(calm);
        Product inactive = make("inactive", "INA-1", false);
        products.saveAll(List.of(main, sibling, inactive));
    }

    @Test
    void returnsDetailWithVariantsImagesAndRelated() {
        ResponseEntity<Map> res = rest.getForEntity("/api/products/main", Map.class);
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(res.getBody().get("slug")).isEqualTo("main");
        assertThat((List<?>) res.getBody().get("variants")).hasSize(1);
        assertThat((List<?>) res.getBody().get("images")).hasSize(1);
        List<Map> related = (List<Map>) res.getBody().get("related");
        assertThat(related).extracting(m -> m.get("slug")).containsExactly("sibling");
    }

    @Test
    void unknownSlugReturns404() {
        ResponseEntity<Map> res = rest.getForEntity("/api/products/ghost", Map.class);
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(res.getBody().get("code")).isEqualTo("PRODUCT_NOT_FOUND");
    }

    @Test
    void inactiveProductReturns404() {
        assertThat(rest.getForEntity("/api/products/inactive", Map.class).getStatusCode())
                .isEqualTo(HttpStatus.NOT_FOUND);
    }
}
