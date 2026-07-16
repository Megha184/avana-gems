package com.avnagems.api.catalog;

import java.math.BigDecimal;
import java.util.List;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@Profile("dev")
public class DevCatalogSeeder implements CommandLineRunner {

    private final ProductRepository products;
    private final CollectionRepository collections;

    public DevCatalogSeeder(ProductRepository products, CollectionRepository collections) {
        this.products = products;
        this.collections = collections;
    }

    @Override
    @Transactional
    public void run(String... args) {
        if (products.count() > 0) {
            return; // idempotent — never double-seed
        }
        Collection roseQuartz = collection("Rose Quartz", "rose-quartz", CollectionType.STONE, 1);
        Collection amethyst = collection("Amethyst", "amethyst", CollectionType.STONE, 2);
        Collection love = collection("Love", "love", CollectionType.PURPOSE, 1);
        Collection calm = collection("Calm & Sleep", "calm-sleep", CollectionType.PURPOSE, 2);
        Collection taurus = collection("Taurus", "taurus", CollectionType.ZODIAC, 1);
        collections.saveAll(List.of(roseQuartz, amethyst, love, calm, taurus));

        products.save(product("Rose Quartz Bracelet", "rose-quartz-bracelet",
                "Natural rose quartz, 8mm beads. The stone of universal love.",
                "Lab Certified", true, "RQB", "1999", "1499", 12,
                List.of(roseQuartz, love)));
        products.save(product("Amethyst Cluster", "amethyst-cluster",
                "Raw amethyst cluster for calm and restful sleep.",
                "Lab Certified", false, "AMC", "2499", "1999", 6,
                List.of(amethyst, calm)));
        products.save(product("Taurus Zodiac Kit", "taurus-zodiac-kit",
                "Curated crystal set aligned to Taurus energy.",
                "Lab Certified", true, "TZK", "3499", "2799", 0,
                List.of(taurus, calm)));
    }

    private Collection collection(String name, String slug, CollectionType type, int sortOrder) {
        Collection c = new Collection();
        c.setName(name);
        c.setSlug(slug);
        c.setCollectionType(type);
        c.setSortOrder(sortOrder);
        c.setActive(true);
        return c;
    }

    private Product product(String name, String slug, String description, String cert,
                            boolean sellingFast, String skuPrefix,
                            String mrp, String selling, int stock, List<Collection> colls) {
        Product p = new Product();
        p.setName(name);
        p.setSlug(slug);
        p.setDescription(description);
        p.setCertificationLabel(cert);
        p.setSellingFast(sellingFast);
        p.setActive(true);
        ProductVariant v = new ProductVariant();
        v.setLabel("Standard");
        v.setMrp(new BigDecimal(mrp));
        v.setSellingPrice(new BigDecimal(selling));
        v.setStockQty(stock);
        v.setSku(skuPrefix + "-STD");
        p.addVariant(v);
        ProductImage img = new ProductImage();
        img.setUrl("https://placehold.co/600x600?text=" + slug);
        img.setSortOrder(0);
        p.addImage(img);
        colls.forEach(p.getCollections()::add);
        p.recomputeDenormalized();
        return p;
    }
}
