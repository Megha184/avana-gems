package com.avnagems.api.catalog;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Seeds the real Avana Gems catalog (from the brand's own product photos/reels) for the
 * {@code dev} profile. Runs only when the catalog is empty; to reseed a clean catalog after
 * changes, wipe the dev database ({@code docker compose down -v}) and start again.
 *
 * <p>Product images live under {@code frontend/public/products/} (served at
 * {@code /products/<slug>.jpg}). Swap any JPG of the same name to change a photo.</p>
 */
@Component
@Profile("dev")
@Order(0)
public class DevCatalogSeeder implements CommandLineRunner {

    // Products that also have a reel video at /products/<slug>.mp4 (plays on the product page).
    private static final Set<String> WITH_VIDEO = Set.of(
            "rose-quartz-bracelet", "sandstone-bracelet", "selenite-charging-plate",
            "pyrite-money-bracelet", "carnelian-apple", "clear-quartz-apple", "tiger-eye-bracelet",
            "dragon-eye-bracelet", "jade-luck-locket", "green-aventurine-bracelet",
            "k2-jasper-bracelet", "dalmatian-jasper-elephant", "sun-stone-elephant");

    private final ProductRepository products;
    private final CollectionRepository collections;
    private final Map<String, Collection> byslug = new LinkedHashMap<>();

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

        // --- Purpose collections ---
        coll("Love", "love", CollectionType.PURPOSE, 1);
        coll("Calm & Sleep", "calm-sleep", CollectionType.PURPOSE, 2);
        coll("Protection", "protection", CollectionType.PURPOSE, 3);
        coll("Abundance & Wealth", "abundance-wealth", CollectionType.PURPOSE, 4);
        coll("Clarity", "clarity", CollectionType.PURPOSE, 5);
        coll("Creativity", "creativity", CollectionType.PURPOSE, 6);
        // --- Stone collections ---
        coll("Rose Quartz", "rose-quartz", CollectionType.STONE, 1);
        coll("Sandstone", "sandstone", CollectionType.STONE, 2);
        coll("Selenite", "selenite", CollectionType.STONE, 3);
        coll("Pyrite", "pyrite", CollectionType.STONE, 4);
        coll("Carnelian", "carnelian", CollectionType.STONE, 5);
        coll("Clear Quartz", "clear-quartz", CollectionType.STONE, 6);
        coll("Tiger Eye", "tiger-eye", CollectionType.STONE, 7);
        coll("Dragon Eye", "dragon-eye", CollectionType.STONE, 8);
        coll("Jade", "jade", CollectionType.STONE, 9);
        coll("Green Aventurine", "green-aventurine", CollectionType.STONE, 10);
        coll("K2 Jasper", "k2-jasper", CollectionType.STONE, 11);
        coll("Dalmatian Jasper", "dalmatian-jasper", CollectionType.STONE, 12);
        coll("Sun Stone", "sun-stone", CollectionType.STONE, 13);
        collections.saveAll(byslug.values());

        // --- Products (image = /products/<slug>.jpg) ---
        product("Rose Quartz Bracelet", "rose-quartz-bracelet",
                "The Crystal of Love & Healing. Opens the Heart Chakra — for love repair, stress relief, "
                        + "better sleep and emotional healing. Natural 8mm rose quartz beads.",
                "Lab Certified", true, "RQB", "1499", "1099", 20,
                List.of("rose-quartz", "love", "calm-sleep"));
        product("Sandstone Bracelet", "sandstone-bracelet",
                "The Crystal of Creativity. Boosts confidence and drive — a favourite for students and "
                        + "artists — and repairs the Sacral Chakra. 8mm shimmering goldstone beads.",
                "Lab Certified", false, "SAND", "1799", "1299", 12,
                List.of("sandstone", "creativity", "abundance-wealth"));
        product("Selenite Charging Plate", "selenite-charging-plate",
                "Charges your crystals naturally and raises their vibration. A 7-chakra engraved selenite "
                        + "plate for protection from negativity and daily cleansing of your bracelets and stones.",
                "Natural Selenite", true, "SEL", "1299", "899", 15,
                List.of("selenite", "protection", "clarity"));
        product("Pyrite Money Bracelet", "pyrite-money-bracelet",
                "The Money Magnet. Activates the Solar Plexus for wealth, clearing debt and business growth. "
                        + "Natural pyrite beads.",
                "Lab Certified", true, "PYR", "1499", "1199", 10,
                List.of("pyrite", "abundance-wealth"));
        product("Carnelian Crystal Apple", "carnelian-apple",
                "Improves health and motivation, removes anger and releases fear. A hand-carved carnelian "
                        + "apple to energise any space.",
                "Lab Certified", false, "CARN", "2499", "1899", 6,
                List.of("carnelian", "creativity", "protection"));
        product("Clear Quartz Crystal Apple", "clear-quartz-apple",
                "The most powerful crystal for manifestation. Brings positivity, increases vibration and "
                        + "turns your intentions into reality. Hand-carved clear quartz apple.",
                "Lab Certified", false, "CQAP", "2699", "1999", 6,
                List.of("clear-quartz", "clarity", "abundance-wealth"));
        product("Tiger's Eye Protection Bracelet", "tiger-eye-bracelet",
                "Evil-eye protection, sharper concentration and boosted confidence — best for students and "
                        + "children. Natural tiger's eye beads.",
                "Lab Certified", true, "TIGE", "1299", "999", 18,
                List.of("tiger-eye", "protection", "clarity"));
        product("Dragon Eye Bracelet", "dragon-eye-bracelet",
                "Very rare and hard to find — the most powerful stone for removing negativity and shielding "
                        + "your aura. Natural dragon-eye (red tiger's eye) beads.",
                "Lab Certified", false, "DRGE", "1999", "1499", 8,
                List.of("dragon-eye", "protection"));
        product("Jade Luck Locket", "jade-luck-locket",
                "Increases luck, attracts opportunities, heals health and turns dreams into reality. Natural "
                        + "jade donut locket on an adjustable cord.",
                "Lab Certified", false, "JADE", "1799", "1399", 9,
                List.of("jade", "abundance-wealth", "love"));
        product("Green Aventurine Bracelet", "green-aventurine-bracelet",
                "The Crystal of Opportunity. Works on the Heart Chakra for prosperity and luck, soothes skin "
                        + "allergies and clears emotional blockages. Natural green aventurine beads.",
                "Lab Certified", false, "GAVN", "1299", "999", 14,
                List.of("green-aventurine", "abundance-wealth", "love"));
        product("K2 Jasper Bracelet", "k2-jasper-bracelet",
                "Very rare and powerful. Opens the Crown Chakra for psychic ability, mental clarity and "
                        + "clearer communication. Natural K2 (azurite-in-granite) beads.",
                "Lab Certified", false, "K2JP", "2499", "1899", 5,
                List.of("k2-jasper", "clarity"));
        product("Dalmatian Jasper Elephant", "dalmatian-jasper-elephant",
                "A hand-carved dalmatian jasper elephant for money, protection, loyal relationships and luck.",
                "Lab Certified", false, "DALM", "1499", "1199", 7,
                List.of("dalmatian-jasper", "abundance-wealth", "protection"));
        product("Sun Stone Elephant", "sun-stone-elephant",
                "A hand-carved sun stone elephant for power and strength — enhances leadership and eases "
                        + "spinal and throat issues.",
                "Lab Certified", false, "SUNE", "1699", "1299", 7,
                List.of("sun-stone", "protection", "abundance-wealth"));
        product("Crystal Lotus Candle Holders", "crystal-candle-holders",
                "Beautiful hand-carved crystal lotus candle holders — perfect vibe-setters for meditation, "
                        + "puja and cosy evenings. Sold as a set.",
                "Hand Crafted", false, "CNDL", "1199", "899", 20,
                List.of("calm-sleep"));
        product("Nine Planets Navgraha Crystal Set", "nine-planets-set",
                "Balance the energy of the nine planets (Navgraha) in your home with this curated crystal set "
                        + "in a handmade wooden box — a powerful remedy for harmony and prosperity.",
                "Lab Certified", false, "NAVG", "3999", "2999", 5,
                List.of("protection", "abundance-wealth"));
    }

    private void coll(String name, String slug, CollectionType type, int sortOrder) {
        Collection c = new Collection();
        c.setName(name);
        c.setSlug(slug);
        c.setCollectionType(type);
        c.setSortOrder(sortOrder);
        c.setActive(true);
        byslug.put(slug, c);
    }

    private void product(String name, String slug, String description, String cert,
                         boolean sellingFast, String skuPrefix, String mrp, String selling, int stock,
                         List<String> collectionSlugs) {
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
        img.setUrl("/products/" + slug + ".jpg");
        img.setSortOrder(0);
        p.addImage(img);
        // Reel video as a second media item (sortOrder 1) — the product page plays it as the
        // main media; the photo (sortOrder 0) stays the card/thumbnail image.
        if (WITH_VIDEO.contains(slug)) {
            ProductImage vid = new ProductImage();
            vid.setUrl("/products/" + slug + ".mp4");
            vid.setSortOrder(1);
            p.addImage(vid);
        }
        for (String cs : collectionSlugs) {
            Collection c = byslug.get(cs);
            if (c != null) {
                p.getCollections().add(c);
            }
        }
        p.recomputeDenormalized();
        products.save(p);
    }
}
