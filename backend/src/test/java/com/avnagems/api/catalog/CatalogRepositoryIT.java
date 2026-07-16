package com.avnagems.api.catalog;

import com.avnagems.api.AbstractIntegrationTest;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import static org.assertj.core.api.Assertions.assertThat;

class CatalogRepositoryIT extends AbstractIntegrationTest {

    @Autowired ProductRepository products;
    @Autowired CollectionRepository collections;

    private Product buildProduct(String slug, String sku, String mrp, String selling, int stock) {
        Product p = new Product();
        p.setName("Rose Quartz Bracelet");
        p.setSlug(slug);
        p.setDescription("Natural rose quartz, 8mm beads.");
        p.setCertificationLabel("Lab Certified");
        ProductVariant v = new ProductVariant();
        v.setLabel("8mm");
        v.setMrp(new BigDecimal(mrp));
        v.setSellingPrice(new BigDecimal(selling));
        v.setStockQty(stock);
        v.setSku(sku);
        p.addVariant(v);
        ProductImage img = new ProductImage();
        img.setUrl("https://cdn.example/rq.jpg");
        img.setSortOrder(0);
        p.addImage(img);
        p.recomputeDenormalized();
        return p;
    }

    @Test
    void savesGraphAndRecomputesDenormalizedFields() {
        Product p = buildProduct("rose-quartz-bracelet", "RQ-8MM", "1999.00", "1499.00", 5);
        Product saved = products.save(p);

        assertThat(saved.getId()).isNotNull();
        assertThat(saved.getMinPrice()).isEqualByComparingTo("1499.00");
        assertThat(saved.getMaxDiscountPercent()).isEqualTo(25); // (1999-1499)/1999 = 25.0%
        assertThat(saved.getTotalStock()).isEqualTo(5);
        assertThat(saved.getVariants()).hasSize(1);
        assertThat(saved.getImages()).hasSize(1);
    }

    @Test
    void findsActiveProductBySlugAndLinksCollections() {
        Collection stone = new Collection();
        stone.setName("Rose Quartz");
        stone.setSlug("rose-quartz");
        stone.setCollectionType(CollectionType.STONE);
        stone.setSortOrder(1);
        collections.save(stone);

        Product p = buildProduct("rq-slug", "RQ-X", "1000.00", "800.00", 3);
        p.getCollections().add(stone);
        products.save(p);

        assertThat(products.findBySlugAndActiveTrue("rq-slug"))
                .get()
                .satisfies(found -> assertThat(found.getCollections())
                        .extracting(Collection::getSlug).containsExactly("rose-quartz"));
        assertThat(products.existsByVariantsSku("RQ-X")).isTrue();
        assertThat(products.existsByVariantsSku("NOPE")).isFalse();
    }

    @Test
    void listsActiveCollectionsInSortOrder() {
        Collection a = new Collection();
        a.setName("Love"); a.setSlug("love");
        a.setCollectionType(CollectionType.PURPOSE); a.setSortOrder(2);
        Collection b = new Collection();
        b.setName("Protection"); b.setSlug("protection");
        b.setCollectionType(CollectionType.PURPOSE); b.setSortOrder(1);
        collections.save(a);
        collections.save(b);

        assertThat(collections.findByActiveTrueOrderBySortOrderAscNameAsc())
                .extracting(Collection::getSlug)
                .containsSubsequence("protection", "love"); // sortOrder 1 before 2
    }
}
