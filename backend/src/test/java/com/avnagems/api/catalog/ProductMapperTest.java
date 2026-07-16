package com.avnagems.api.catalog;

import com.avnagems.api.catalog.dto.ProductDetail;
import com.avnagems.api.catalog.dto.ProductSummary;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ProductMapperTest {

    private final ProductMapper mapper = new ProductMapper();

    private ProductVariant variant(String label, String mrp, String selling, int stock, String sku) {
        ProductVariant v = new ProductVariant();
        v.setLabel(label);
        v.setMrp(new BigDecimal(mrp));
        v.setSellingPrice(new BigDecimal(selling));
        v.setStockQty(stock);
        v.setSku(sku);
        return v;
    }

    private Product product() {
        Product p = new Product();
        p.setName("Amethyst Cluster");
        p.setSlug("amethyst-cluster");
        p.setDescription("Raw amethyst.");
        p.setCertificationLabel("Lab Certified");
        p.setSellingFast(true);
        p.setAvgRating(new BigDecimal("4.5"));
        p.setReviewCount(12);
        // representative variant is the lowest selling price (Small @ 800)
        p.addVariant(variant("Large", "2000", "1800", 0, "AM-L"));
        p.addVariant(variant("Small", "1000", "800", 4, "AM-S"));
        ProductImage a = new ProductImage(); a.setUrl("b.jpg"); a.setSortOrder(1);
        ProductImage b = new ProductImage(); b.setUrl("a.jpg"); b.setSortOrder(0);
        p.addImage(a);
        p.addImage(b);
        p.recomputeDenormalized();
        return p;
    }

    @Test
    void summaryUsesLowestPricedVariantAndPrimaryImage() {
        ProductSummary s = mapper.toSummary(product());
        assertThat(s.slug()).isEqualTo("amethyst-cluster");
        assertThat(s.sellingPrice()).isEqualByComparingTo("800");
        assertThat(s.mrp()).isEqualByComparingTo("1000");
        assertThat(s.discountPercent()).isEqualTo(20);
        assertThat(s.imageUrl()).isEqualTo("a.jpg"); // lowest sortOrder
        assertThat(s.sellingFast()).isTrue();
        assertThat(s.soldOut()).isFalse();
        assertThat(s.avgRating()).isEqualByComparingTo("4.5");
        assertThat(s.reviewCount()).isEqualTo(12);
    }

    @Test
    void soldOutWhenAllVariantsOutOfStock() {
        Product p = new Product();
        p.setName("Gone"); p.setSlug("gone");
        p.addVariant(variant("only", "100", "100", 0, "G-1"));
        p.recomputeDenormalized();
        assertThat(mapper.toSummary(p).soldOut()).isTrue();
    }

    @Test
    void detailIncludesSortedImagesVariantsCollectionsAndRelated() {
        Product related = new Product();
        related.setName("Rel"); related.setSlug("rel");
        related.addVariant(variant("v", "500", "400", 2, "R-1"));
        related.recomputeDenormalized();

        Collection c = new Collection();
        c.setName("Calm"); c.setSlug("calm");
        c.setCollectionType(CollectionType.PURPOSE); c.setSortOrder(1);
        Product p = product();
        p.getCollections().add(c);

        ProductDetail d = mapper.toDetail(p, List.of(related));
        assertThat(d.images()).extracting("url").containsExactly("a.jpg", "b.jpg"); // sorted
        assertThat(d.variants()).extracting("sku").containsExactlyInAnyOrder("AM-L", "AM-S");
        assertThat(d.variants()).anySatisfy(v -> {
            if (v.sku().equals("AM-L")) assertThat(v.soldOut()).isTrue();
        });
        assertThat(d.collections()).extracting("slug").containsExactly("calm");
        assertThat(d.related()).extracting("slug").containsExactly("rel");
    }
}
