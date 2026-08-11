package com.avnagems.api.catalog;

import java.math.BigDecimal;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Seeds the loose-gemstone demo product (Yellow Sapphire / Pukhraj) for the {@code dev}
 * profile. Guarded by slug, so it runs on every startup and only inserts if missing — an
 * already-seeded database picks it up on the next restart without a wipe.
 *
 * <p>Each individual stone is a {@link ProductVariant} (carat + shape, own price, stock 1 —
 * one-of-a-kind), which is how the storefront's variant selector + cart already work.</p>
 */
@Component
@Profile("dev")
@Order(3)
public class DevGemstoneSeeder implements CommandLineRunner {

    private final ProductRepository products;
    private final CollectionRepository collections;

    public DevGemstoneSeeder(ProductRepository products, CollectionRepository collections) {
        this.products = products;
        this.collections = collections;
    }

    @Override
    @Transactional
    public void run(String... args) {
        if (products.existsBySlug("yellow-sapphire")) {
            return;
        }
        Product p = new Product();
        p.setName("Yellow Sapphire (Pukhraj)");
        p.setSlug("yellow-sapphire");
        p.setDescription("Natural, untreated yellow sapphire (Pukhraj) — the stone of Jupiter, "
                + "worn for wisdom, prosperity and clarity of purpose. Each piece below is a single, "
                + "one-of-a-kind stone; select the exact carat and cut you'd like.");
        p.setCertificationLabel("Lab Certified · Natural");
        p.setSellingFast(true);
        p.setActive(true);
        addStone(p, "Heart · 1.10 ct", "YS-H110", "12900", "9900");
        addStone(p, "Heart · 1.58 ct", "YS-H158", "18500", "14200");
        addStone(p, "Oval · 0.92 ct", "YS-O092", "10500", "7900");
        addStone(p, "Pear · 0.73 ct", "YS-P073", "7900", "5900");
        addImage(p, "/products/yellow-sapphire.jpg", 0);
        addImage(p, "/products/yellow-sapphire-2.jpg", 1);
        p.getCollections().add(ensureCollection("Yellow Sapphire", "yellow-sapphire", CollectionType.STONE, 14));
        p.getCollections().add(ensureCollection("Abundance & Wealth", "abundance-wealth", CollectionType.PURPOSE, 4));
        p.getCollections().add(ensureCollection("Clarity", "clarity", CollectionType.PURPOSE, 5));
        p.recomputeDenormalized();
        products.save(p);
    }

    private Collection ensureCollection(String name, String slug, CollectionType type, int sortOrder) {
        return collections.findBySlug(slug).orElseGet(() -> {
            Collection c = new Collection();
            c.setName(name);
            c.setSlug(slug);
            c.setCollectionType(type);
            c.setSortOrder(sortOrder);
            c.setActive(true);
            return collections.save(c);
        });
    }

    private void addStone(Product p, String label, String sku, String mrp, String selling) {
        ProductVariant v = new ProductVariant();
        v.setLabel(label);
        v.setMrp(new BigDecimal(mrp));
        v.setSellingPrice(new BigDecimal(selling));
        v.setStockQty(1);
        v.setSku(sku);
        p.addVariant(v);
    }

    private void addImage(Product p, String url, int sortOrder) {
        ProductImage img = new ProductImage();
        img.setUrl(url);
        img.setSortOrder(sortOrder);
        p.addImage(img);
    }
}
