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

class CollectionApiIT extends AbstractIntegrationTest {

    @Autowired TestRestTemplate rest;
    @Autowired ProductRepository products;
    @Autowired CollectionRepository collections;

    @BeforeEach
    void seed() {
        products.deleteAll();
        collections.deleteAll();
        Collection stone = new Collection();
        stone.setName("Rose Quartz"); stone.setSlug("rose-quartz");
        stone.setCollectionType(CollectionType.STONE); stone.setSortOrder(1);
        Collection hidden = new Collection();
        hidden.setName("Hidden"); hidden.setSlug("hidden-coll");
        hidden.setCollectionType(CollectionType.CURATED); hidden.setSortOrder(9);
        hidden.setActive(false);
        collections.save(stone);
        collections.save(hidden);

        Product p = new Product();
        p.setName("RQ Bracelet"); p.setSlug("rq-bracelet");
        ProductVariant v = new ProductVariant();
        v.setLabel("std"); v.setMrp(new BigDecimal("1000"));
        v.setSellingPrice(new BigDecimal("800")); v.setStockQty(5); v.setSku("RQ-1");
        p.addVariant(v);
        p.getCollections().add(stone);
        p.recomputeDenormalized();
        products.save(p);
    }

    @Test
    void listsOnlyActiveCollections() {
        ResponseEntity<List> res = rest.getForEntity("/api/collections", List.class);
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat((List<Map>) (List) res.getBody())
                .extracting(m -> m.get("slug"))
                .containsExactly("rose-quartz")
                .doesNotContain("hidden-coll");
    }

    @Test
    void collectionDetailReturnsMetaAndProducts() {
        ResponseEntity<Map> res = rest.getForEntity("/api/collections/rose-quartz", Map.class);
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.OK);
        Map collection = (Map) res.getBody().get("collection");
        assertThat(collection.get("name")).isEqualTo("Rose Quartz");
        assertThat(collection.get("collectionType")).isEqualTo("STONE");
        Map productsPage = (Map) res.getBody().get("products");
        assertThat(productsPage.get("totalElements")).isEqualTo(1);
    }

    @Test
    void unknownCollectionReturns404() {
        ResponseEntity<Map> res = rest.getForEntity("/api/collections/ghost", Map.class);
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(res.getBody().get("code")).isEqualTo("COLLECTION_NOT_FOUND");
    }

    @Test
    void inactiveCollectionDetailReturns404() {
        ResponseEntity<Map> res = rest.getForEntity("/api/collections/hidden-coll", Map.class);
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(res.getBody().get("code")).isEqualTo("COLLECTION_NOT_FOUND");
    }
}
