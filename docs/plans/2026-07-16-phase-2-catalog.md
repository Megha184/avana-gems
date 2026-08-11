# Avna Gems Phase 2: Catalog + Storefront Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** A browsable product catalog — schema, public read APIs (list/filter/sort/paginate, product detail, collections), ADMIN-only write APIs to manage it, a dev seed, and the full React storefront (home rails, collection/listing pages, product page, product cards).

**Architecture:** New `catalog` module in the existing Spring Boot monolith (`com.avnagems.api.catalog`). Products own variants and images (`@OneToMany`) and link to typed collections (`@ManyToMany`). Hot read fields the storefront sorts and filters on — representative price, max discount, total stock — are **denormalized onto `products`** (mirroring the spec's already-denormalized `avg_rating`/`review_count`) and recomputed on every admin write, so listing is a single paginated query with no aggregation. Read endpoints are public; write endpoints sit under `/api/admin/**` (ADMIN role, enforced by the Phase 1 security chain). React storefront consumes the read APIs via the existing `api<T>` client.

**Tech Stack:** Java 17, Spring Boot 3.4.x (web, data-jpa, validation, flyway), PostgreSQL 16, Testcontainers, React 18 + Vite + TypeScript, react-router, vitest + @testing-library/react.

## Global Constraints

- Java 17; Spring Boot 3.4.x; Maven. (Carried from Phase 1 — spec targets 21, only JDK 17 installed locally.)
- Base package `com.avnagems.api`. All REST endpoints under `/api/`.
- PostgreSQL only (no H2 — integration tests use Testcontainers `postgres:16-alpine` via the Phase 1 `AbstractIntegrationTest`).
- All schema changes via Flyway migrations in `src/main/resources/db/migration/`. **Phase 1 ended at `V1`; Phase 2 migrations start at `V2`.**
- Error responses always `{"code": "...", "message": "..."}` (spec §9), thrown as `ApiException(HttpStatus, code, message)` and rendered by the existing `GlobalExceptionHandler`.
- Money is `BigDecimal` in Java / `NUMERIC(10,2)` in Postgres. Currency INR only, GST-inclusive prices (spec §8); no GST math in this phase.
- Discount % is **computed**, never stored on a variant: `round((mrp − selling_price) / mrp × 100)`, half-up, clamped to `[0,100]` (spec §4).
- Read endpoints (`/api/products/**`, `/api/collections/**`) are public (`permitAll`). Write endpoints live under `/api/admin/**` and require `ROLE_ADMIN` (already wired in Phase 1 `SecurityConfig`).
- Slugs are caller-supplied and validated `^[a-z0-9-]+$`, unique per table. No auto-slugify in v1.
- Combos are ordinary products (spec §4) — no bundle schema.
- Frontend: TypeScript, Vite, react-router; reuse the Phase 1 `api<T>` client and `tokenStore`. API base path `/api` (Vite dev proxy to `:8080`).
- Commit after every green test cycle. Commit messages end with `Co-Authored-By: Claude Opus 4.8 <noreply@anthropic.com>`.

**Repo layout added by this plan (extends Phase 1):**

```
backend/src/main/java/com/avnagems/api/
├── common/            # + PageResponse, PricingUtil
└── catalog/
    ├── Product.java  ProductVariant.java  ProductImage.java
    ├── Collection.java  CollectionType.java
    ├── ProductRepository.java  CollectionRepository.java
    ├── ProductMapper.java  CatalogService.java  CatalogController.java
    ├── admin/         # AdminCatalogService, AdminCatalogController
    ├── dto/           # ProductSummary, ProductDetail, VariantDto, ImageDto,
    │                  #   CollectionDto, CollectionDetailResponse, write requests
    └── DevCatalogSeeder.java   # @Profile("dev")

frontend/src/
├── api/catalog.ts          # types + list/get functions
├── lib/format.ts           # formatInr, computeCardPricing (pure, tested)
├── components/ProductCard.tsx  Rating.tsx
└── pages/ListingPage.tsx  ProductPage.tsx  HomePage.tsx (rewritten)
```

---

### Task 1: Catalog schema migration (V2)

**Files:**
- Create: `backend/src/main/resources/db/migration/V2__create_catalog.sql`
- Test: `backend/src/test/java/com/avnagems/api/catalog/CatalogSchemaIT.java`

**Interfaces:**
- Consumes: Phase 1 `AbstractIntegrationTest` (Testcontainers + Flyway).
- Produces: tables `collections`, `products`, `product_variants`, `product_images`, `product_collections`, with the denormalized read columns on `products` (`min_price`, `max_discount_percent`, `total_stock`, plus review columns defaulted for Phase 5).

- [ ] **Step 1: Write the failing schema test**

`backend/src/test/java/com/avnagems/api/catalog/CatalogSchemaIT.java`:

```java
package com.avnagems.api.catalog;

import com.avnagems.api.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.assertj.core.api.Assertions.assertThat;

class CatalogSchemaIT extends AbstractIntegrationTest {

    @Autowired JdbcTemplate jdbc;

    private int tableCount(String table) {
        return jdbc.queryForObject(
                "SELECT count(*) FROM information_schema.tables WHERE table_name = ?",
                Integer.class, table);
    }

    @Test
    void catalogTablesExist() {
        assertThat(tableCount("collections")).isEqualTo(1);
        assertThat(tableCount("products")).isEqualTo(1);
        assertThat(tableCount("product_variants")).isEqualTo(1);
        assertThat(tableCount("product_images")).isEqualTo(1);
        assertThat(tableCount("product_collections")).isEqualTo(1);
    }

    @Test
    void productsHaveDenormalizedReadColumns() {
        Integer count = jdbc.queryForObject("""
            SELECT count(*) FROM information_schema.columns
            WHERE table_name = 'products'
              AND column_name IN ('min_price','max_discount_percent','total_stock',
                                  'avg_rating','review_count','slug','active')
            """, Integer.class);
        assertThat(count).isEqualTo(7);
    }

    @Test
    void variantSkuIsUnique() {
        Integer count = jdbc.queryForObject("""
            SELECT count(*) FROM information_schema.table_constraints
            WHERE table_name = 'product_variants' AND constraint_type = 'UNIQUE'
            """, Integer.class);
        assertThat(count).isGreaterThanOrEqualTo(1);
    }
}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `cd backend && JAVA_HOME=/opt/homebrew/opt/openjdk@17 TESTCONTAINERS_DOCKER_SOCKET_OVERRIDE=/var/run/docker.sock ./mvnw test -Dtest=CatalogSchemaIT`
Expected: FAIL — tables do not exist (counts are 0).

> **Environment note (from Phase 1):** every `./mvnw test` in this plan needs `JAVA_HOME=/opt/homebrew/opt/openjdk@17` and `TESTCONTAINERS_DOCKER_SOCKET_OVERRIDE=/var/run/docker.sock` (Colima). The pom already pins docker-java `api.version=1.43`. The README documents the full recipe. Commands below omit the prefix for brevity — include it.

- [ ] **Step 3: Write the migration**

`backend/src/main/resources/db/migration/V2__create_catalog.sql`:

```sql
CREATE TABLE collections (
    id              BIGSERIAL PRIMARY KEY,
    name            VARCHAR(120) NOT NULL,
    slug            VARCHAR(160) NOT NULL UNIQUE,
    collection_type VARCHAR(20)  NOT NULL,
    sort_order      INT          NOT NULL DEFAULT 0,
    active          BOOLEAN      NOT NULL DEFAULT true,
    CONSTRAINT collections_type_check
        CHECK (collection_type IN ('STONE', 'PURPOSE', 'ZODIAC', 'CURATED'))
);

CREATE TABLE products (
    id                   BIGSERIAL PRIMARY KEY,
    name                 VARCHAR(200)  NOT NULL,
    slug                 VARCHAR(200)  NOT NULL UNIQUE,
    description          TEXT,
    certification_label  VARCHAR(120),
    selling_fast         BOOLEAN       NOT NULL DEFAULT false,
    active               BOOLEAN       NOT NULL DEFAULT true,
    -- denormalized review fields (populated in Phase 5; defaulted now so sorts work)
    avg_rating           NUMERIC(2,1)  NOT NULL DEFAULT 0.0,
    review_count         INT           NOT NULL DEFAULT 0,
    -- denormalized read fields, recomputed on every admin write
    min_price            NUMERIC(10,2) NOT NULL DEFAULT 0,
    max_discount_percent INT           NOT NULL DEFAULT 0,
    total_stock          INT           NOT NULL DEFAULT 0,
    created_at           TIMESTAMPTZ   NOT NULL DEFAULT now()
);

CREATE TABLE product_variants (
    id            BIGSERIAL PRIMARY KEY,
    product_id    BIGINT        NOT NULL REFERENCES products(id) ON DELETE CASCADE,
    label         VARCHAR(120)  NOT NULL,
    mrp           NUMERIC(10,2) NOT NULL,
    selling_price NUMERIC(10,2) NOT NULL,
    stock_qty     INT           NOT NULL DEFAULT 0,
    sku           VARCHAR(80)   NOT NULL UNIQUE,
    CONSTRAINT variant_price_check CHECK (selling_price <= mrp AND selling_price >= 0)
);

CREATE TABLE product_images (
    id         BIGSERIAL PRIMARY KEY,
    product_id BIGINT       NOT NULL REFERENCES products(id) ON DELETE CASCADE,
    url        VARCHAR(500) NOT NULL,
    sort_order INT          NOT NULL DEFAULT 0
);

CREATE TABLE product_collections (
    product_id    BIGINT NOT NULL REFERENCES products(id) ON DELETE CASCADE,
    collection_id BIGINT NOT NULL REFERENCES collections(id) ON DELETE CASCADE,
    PRIMARY KEY (product_id, collection_id)
);

CREATE INDEX idx_products_active_minprice ON products (active, min_price);
CREATE INDEX idx_variants_product ON product_variants (product_id);
CREATE INDEX idx_images_product ON product_images (product_id);
CREATE INDEX idx_prodcoll_collection ON product_collections (collection_id);
```

- [ ] **Step 4: Run test to verify it passes**

Run: `cd backend && ./mvnw test -Dtest=CatalogSchemaIT`
Expected: PASS (3 tests).

- [ ] **Step 5: Commit**

```bash
git add backend/src/main/resources/db/migration/V2__create_catalog.sql \
        backend/src/test/java/com/avnagems/api/catalog/CatalogSchemaIT.java
git commit -m "feat: catalog schema migration (products, variants, images, collections)

Co-Authored-By: Claude Opus 4.8 <noreply@anthropic.com>"
```

---

### Task 2: Catalog entities + repositories

**Files:**
- Create: `backend/src/main/java/com/avnagems/api/catalog/CollectionType.java`
- Create: `backend/src/main/java/com/avnagems/api/catalog/Collection.java`
- Create: `backend/src/main/java/com/avnagems/api/catalog/Product.java`
- Create: `backend/src/main/java/com/avnagems/api/catalog/ProductVariant.java`
- Create: `backend/src/main/java/com/avnagems/api/catalog/ProductImage.java`
- Create: `backend/src/main/java/com/avnagems/api/catalog/ProductRepository.java`
- Create: `backend/src/main/java/com/avnagems/api/catalog/CollectionRepository.java`
- Test: `backend/src/test/java/com/avnagems/api/catalog/CatalogRepositoryIT.java`

**Interfaces:**
- Consumes: catalog tables (Task 1), `AbstractIntegrationTest` (Phase 1).
- Produces:
  - `enum CollectionType { STONE, PURPOSE, ZODIAC, CURATED }`
  - `Collection` entity (`Long id`, `String name`, `String slug`, `CollectionType collectionType`, `int sortOrder`, `boolean active`; getters/setters).
  - `Product` entity: scalar fields `Long id, String name, String slug, String description, String certificationLabel, boolean sellingFast, boolean active, BigDecimal avgRating, int reviewCount, BigDecimal minPrice, int maxDiscountPercent, int totalStock, Instant createdAt`; associations `List<ProductVariant> variants`, `List<ProductImage> images` (both `cascade = ALL, orphanRemoval = true`, mappedBy `product`), `Set<Collection> collections` (`@ManyToMany`, join table `product_collections`). Helpers: `addVariant(ProductVariant)`, `addImage(ProductImage)`, `clearVariants()`, `clearImages()`, and `recomputeDenormalized()` (sets `minPrice` = min variant `sellingPrice`, `maxDiscountPercent` = max computed discount, `totalStock` = sum of `stockQty`; all zero when no variants).
  - `ProductVariant` entity (`Long id, Product product, String label, BigDecimal mrp, BigDecimal sellingPrice, int stockQty, String sku`).
  - `ProductImage` entity (`Long id, Product product, String url, int sortOrder`).
  - `ProductRepository extends JpaRepository<Product, Long>` with `Optional<Product> findBySlugAndActiveTrue(String)`, `boolean existsBySlug(String)`, `search(...)` and `findRelated(...)` (added in Tasks 4/5), plus `boolean existsByVariantsSku(String sku)` for SKU-uniqueness checks.
  - `CollectionRepository extends JpaRepository<Collection, Long>` with `Optional<Collection> findBySlug(String)`, `boolean existsBySlug(String)`, `List<Collection> findByActiveTrueOrderBySortOrderAscNameAsc()`, `List<Collection> findBySlugIn(Collection<String> slugs)`.

- [ ] **Step 1: Write the failing repository test**

`backend/src/test/java/com/avnagems/api/catalog/CatalogRepositoryIT.java`:

```java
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
```

- [ ] **Step 2: Run test to verify it fails**

Run: `cd backend && ./mvnw test -Dtest=CatalogRepositoryIT`
Expected: FAIL — compilation error (entities/repositories missing).

- [ ] **Step 3: Implement enum + entities**

`backend/src/main/java/com/avnagems/api/catalog/CollectionType.java`:

```java
package com.avnagems.api.catalog;

public enum CollectionType {
    STONE, PURPOSE, ZODIAC, CURATED
}
```

`backend/src/main/java/com/avnagems/api/catalog/Collection.java`:

```java
package com.avnagems.api.catalog;

import jakarta.persistence.*;

@Entity
@Table(name = "collections")
public class Collection {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String name;

    @Column(nullable = false, unique = true)
    private String slug;

    @Enumerated(EnumType.STRING)
    @Column(name = "collection_type", nullable = false)
    private CollectionType collectionType;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    @Column(nullable = false)
    private boolean active = true;

    public Long getId() { return id; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getSlug() { return slug; }
    public void setSlug(String slug) { this.slug = slug; }
    public CollectionType getCollectionType() { return collectionType; }
    public void setCollectionType(CollectionType t) { this.collectionType = t; }
    public int getSortOrder() { return sortOrder; }
    public void setSortOrder(int sortOrder) { this.sortOrder = sortOrder; }
    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }
}
```

`backend/src/main/java/com/avnagems/api/catalog/ProductVariant.java`:

```java
package com.avnagems.api.catalog;

import jakarta.persistence.*;
import java.math.BigDecimal;

@Entity
@Table(name = "product_variants")
public class ProductVariant {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "product_id")
    private Product product;

    @Column(nullable = false)
    private String label;

    @Column(nullable = false)
    private BigDecimal mrp;

    @Column(name = "selling_price", nullable = false)
    private BigDecimal sellingPrice;

    @Column(name = "stock_qty", nullable = false)
    private int stockQty;

    @Column(nullable = false, unique = true)
    private String sku;

    public Long getId() { return id; }
    public Product getProduct() { return product; }
    public void setProduct(Product product) { this.product = product; }
    public String getLabel() { return label; }
    public void setLabel(String label) { this.label = label; }
    public BigDecimal getMrp() { return mrp; }
    public void setMrp(BigDecimal mrp) { this.mrp = mrp; }
    public BigDecimal getSellingPrice() { return sellingPrice; }
    public void setSellingPrice(BigDecimal sellingPrice) { this.sellingPrice = sellingPrice; }
    public int getStockQty() { return stockQty; }
    public void setStockQty(int stockQty) { this.stockQty = stockQty; }
    public String getSku() { return sku; }
    public void setSku(String sku) { this.sku = sku; }
}
```

`backend/src/main/java/com/avnagems/api/catalog/ProductImage.java`:

```java
package com.avnagems.api.catalog;

import jakarta.persistence.*;

@Entity
@Table(name = "product_images")
public class ProductImage {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "product_id")
    private Product product;

    @Column(nullable = false)
    private String url;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    public Long getId() { return id; }
    public Product getProduct() { return product; }
    public void setProduct(Product product) { this.product = product; }
    public String getUrl() { return url; }
    public void setUrl(String url) { this.url = url; }
    public int getSortOrder() { return sortOrder; }
    public void setSortOrder(int sortOrder) { this.sortOrder = sortOrder; }
}
```

`backend/src/main/java/com/avnagems/api/catalog/Product.java`:

```java
package com.avnagems.api.catalog;

import com.avnagems.api.common.PricingUtil;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Entity
@Table(name = "products")
public class Product {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String name;

    @Column(nullable = false, unique = true)
    private String slug;

    @Column(columnDefinition = "text")
    private String description;

    @Column(name = "certification_label")
    private String certificationLabel;

    @Column(name = "selling_fast", nullable = false)
    private boolean sellingFast;

    @Column(nullable = false)
    private boolean active = true;

    @Column(name = "avg_rating", nullable = false)
    private BigDecimal avgRating = BigDecimal.ZERO;

    @Column(name = "review_count", nullable = false)
    private int reviewCount;

    @Column(name = "min_price", nullable = false)
    private BigDecimal minPrice = BigDecimal.ZERO;

    @Column(name = "max_discount_percent", nullable = false)
    private int maxDiscountPercent;

    @Column(name = "total_stock", nullable = false)
    private int totalStock;

    @Column(name = "created_at", nullable = false, updatable = false, insertable = false)
    private Instant createdAt;

    @OneToMany(mappedBy = "product", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<ProductVariant> variants = new ArrayList<>();

    @OneToMany(mappedBy = "product", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<ProductImage> images = new ArrayList<>();

    @ManyToMany
    @JoinTable(name = "product_collections",
            joinColumns = @JoinColumn(name = "product_id"),
            inverseJoinColumns = @JoinColumn(name = "collection_id"))
    private Set<Collection> collections = new HashSet<>();

    public void addVariant(ProductVariant v) { v.setProduct(this); variants.add(v); }
    public void addImage(ProductImage i) { i.setProduct(this); images.add(i); }
    public void clearVariants() { variants.clear(); }
    public void clearImages() { images.clear(); }

    /** Recompute the denormalized read fields from the current variants. */
    public void recomputeDenormalized() {
        if (variants.isEmpty()) {
            this.minPrice = BigDecimal.ZERO;
            this.maxDiscountPercent = 0;
            this.totalStock = 0;
            return;
        }
        this.minPrice = variants.stream().map(ProductVariant::getSellingPrice)
                .min(BigDecimal::compareTo).orElse(BigDecimal.ZERO);
        this.maxDiscountPercent = variants.stream()
                .mapToInt(v -> PricingUtil.discountPercent(v.getMrp(), v.getSellingPrice()))
                .max().orElse(0);
        this.totalStock = variants.stream().mapToInt(ProductVariant::getStockQty).sum();
    }

    public Long getId() { return id; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getSlug() { return slug; }
    public void setSlug(String slug) { this.slug = slug; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public String getCertificationLabel() { return certificationLabel; }
    public void setCertificationLabel(String c) { this.certificationLabel = c; }
    public boolean isSellingFast() { return sellingFast; }
    public void setSellingFast(boolean sellingFast) { this.sellingFast = sellingFast; }
    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }
    public BigDecimal getAvgRating() { return avgRating; }
    public void setAvgRating(BigDecimal avgRating) { this.avgRating = avgRating; }
    public int getReviewCount() { return reviewCount; }
    public void setReviewCount(int reviewCount) { this.reviewCount = reviewCount; }
    public BigDecimal getMinPrice() { return minPrice; }
    public int getMaxDiscountPercent() { return maxDiscountPercent; }
    public int getTotalStock() { return totalStock; }
    public Instant getCreatedAt() { return createdAt; }
    public List<ProductVariant> getVariants() { return variants; }
    public List<ProductImage> getImages() { return images; }
    public Set<Collection> getCollections() { return collections; }
}
```

- [ ] **Step 4: Implement repositories**

`backend/src/main/java/com/avnagems/api/catalog/ProductRepository.java`:

```java
package com.avnagems.api.catalog;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface ProductRepository extends JpaRepository<Product, Long> {

    Optional<Product> findBySlugAndActiveTrue(String slug);

    boolean existsBySlug(String slug);

    @Query("SELECT (count(v) > 0) FROM ProductVariant v WHERE v.sku = :sku")
    boolean existsByVariantsSku(String sku);
}
```

`backend/src/main/java/com/avnagems/api/catalog/CollectionRepository.java`:

```java
package com.avnagems.api.catalog;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CollectionRepository
        extends JpaRepository<com.avnagems.api.catalog.Collection, Long> {

    Optional<com.avnagems.api.catalog.Collection> findBySlug(String slug);

    boolean existsBySlug(String slug);

    List<com.avnagems.api.catalog.Collection> findByActiveTrueOrderBySortOrderAscNameAsc();

    List<com.avnagems.api.catalog.Collection> findBySlugIn(Collection<String> slugs);
}
```

> Note the `java.util.Collection` import collides with the entity `Collection`; the repository fully-qualifies the entity type to keep both usable. This is the one file where that clash occurs.

- [ ] **Step 5: Add `PricingUtil` (needed by `recomputeDenormalized`)**

`backend/src/main/java/com/avnagems/api/common/PricingUtil.java`:

```java
package com.avnagems.api.common;

import java.math.BigDecimal;
import java.math.RoundingMode;

public final class PricingUtil {

    private PricingUtil() {}

    /**
     * Discount percentage as a whole number, half-up, clamped to [0,100].
     * Returns 0 when mrp is null/&le;0 or selling &ge; mrp.
     */
    public static int discountPercent(BigDecimal mrp, BigDecimal sellingPrice) {
        if (mrp == null || sellingPrice == null
                || mrp.compareTo(BigDecimal.ZERO) <= 0
                || sellingPrice.compareTo(mrp) >= 0) {
            return 0;
        }
        BigDecimal pct = mrp.subtract(sellingPrice)
                .multiply(BigDecimal.valueOf(100))
                .divide(mrp, 0, RoundingMode.HALF_UP);
        int value = pct.intValue();
        return Math.max(0, Math.min(100, value));
    }
}
```

- [ ] **Step 6: Run test to verify it passes**

Run: `cd backend && ./mvnw test -Dtest=CatalogRepositoryIT`
Expected: PASS (3 tests).

- [ ] **Step 7: Commit**

```bash
git add backend/src/main/java/com/avnagems/api/catalog \
        backend/src/main/java/com/avnagems/api/common/PricingUtil.java \
        backend/src/test/java/com/avnagems/api/catalog/CatalogRepositoryIT.java
git commit -m "feat: catalog entities, repositories, pricing util

Co-Authored-By: Claude Opus 4.8 <noreply@anthropic.com>"
```

---

### Task 3: DTOs + ProductMapper (pricing/representation)

**Files:**
- Create: `backend/src/main/java/com/avnagems/api/common/PageResponse.java`
- Create: `backend/src/main/java/com/avnagems/api/catalog/dto/VariantDto.java`
- Create: `backend/src/main/java/com/avnagems/api/catalog/dto/ImageDto.java`
- Create: `backend/src/main/java/com/avnagems/api/catalog/dto/CollectionDto.java`
- Create: `backend/src/main/java/com/avnagems/api/catalog/dto/ProductSummary.java`
- Create: `backend/src/main/java/com/avnagems/api/catalog/dto/ProductDetail.java`
- Create: `backend/src/main/java/com/avnagems/api/catalog/ProductMapper.java`
- Test: `backend/src/test/java/com/avnagems/api/catalog/ProductMapperTest.java`
- Test: `backend/src/test/java/com/avnagems/api/common/PricingUtilTest.java`

**Interfaces:**
- Consumes: `Product`, `ProductVariant`, `ProductImage`, `Collection` (Task 2), `PricingUtil` (Task 2).
- Produces:
  - `record PageResponse<T>(List<T> content, int page, int size, long totalElements, int totalPages)` with `static <T> PageResponse<T> of(org.springframework.data.domain.Page<T> page)`.
  - `record VariantDto(Long id, String label, BigDecimal mrp, BigDecimal sellingPrice, int discountPercent, int stockQty, String sku, boolean soldOut)`.
  - `record ImageDto(String url, int sortOrder)`.
  - `record CollectionDto(Long id, String name, String slug, CollectionType collectionType, int sortOrder)`.
  - `record ProductSummary(Long id, String name, String slug, String imageUrl, BigDecimal mrp, BigDecimal sellingPrice, int discountPercent, BigDecimal avgRating, int reviewCount, boolean sellingFast, boolean soldOut)` — prices come from the **representative variant** (lowest `sellingPrice`).
  - `record ProductDetail(Long id, String name, String slug, String description, String certificationLabel, BigDecimal avgRating, int reviewCount, boolean sellingFast, boolean soldOut, List<ImageDto> images, List<VariantDto> variants, List<CollectionDto> collections, List<ProductSummary> related)`.
  - `ProductMapper` bean: `ProductSummary toSummary(Product)`, `ProductDetail toDetail(Product, List<Product> related)`.

- [ ] **Step 1: Write the failing PricingUtil test**

`backend/src/test/java/com/avnagems/api/common/PricingUtilTest.java`:

```java
package com.avnagems.api.common;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class PricingUtilTest {

    @Test
    void computesRoundedDiscount() {
        assertThat(PricingUtil.discountPercent(new BigDecimal("1999"), new BigDecimal("1499")))
                .isEqualTo(25); // 25.0125 -> 25
        assertThat(PricingUtil.discountPercent(new BigDecimal("1000"), new BigDecimal("750")))
                .isEqualTo(25);
        assertThat(PricingUtil.discountPercent(new BigDecimal("300"), new BigDecimal("200")))
                .isEqualTo(33); // 33.33 -> 33
    }

    @Test
    void zeroWhenNoDiscountOrBadInput() {
        assertThat(PricingUtil.discountPercent(new BigDecimal("500"), new BigDecimal("500"))).isZero();
        assertThat(PricingUtil.discountPercent(new BigDecimal("500"), new BigDecimal("600"))).isZero();
        assertThat(PricingUtil.discountPercent(BigDecimal.ZERO, new BigDecimal("10"))).isZero();
        assertThat(PricingUtil.discountPercent(null, new BigDecimal("10"))).isZero();
    }
}
```

- [ ] **Step 2: Run it (PricingUtil already exists from Task 2) — expect PASS**

Run: `cd backend && ./mvnw test -Dtest=PricingUtilTest`
Expected: PASS (2 tests). (PricingUtil was implemented in Task 2; this test pins its contract.)

- [ ] **Step 3: Write the failing ProductMapper test**

`backend/src/test/java/com/avnagems/api/catalog/ProductMapperTest.java`:

```java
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
```

- [ ] **Step 4: Run test to verify it fails**

Run: `cd backend && ./mvnw test -Dtest=ProductMapperTest`
Expected: FAIL — compilation error (DTOs and `ProductMapper` missing).

- [ ] **Step 5: Implement DTOs**

`backend/src/main/java/com/avnagems/api/common/PageResponse.java`:

```java
package com.avnagems.api.common;

import java.util.List;
import org.springframework.data.domain.Page;

public record PageResponse<T>(List<T> content, int page, int size,
                              long totalElements, int totalPages) {
    public static <T> PageResponse<T> of(Page<T> page) {
        return new PageResponse<>(page.getContent(), page.getNumber(), page.getSize(),
                page.getTotalElements(), page.getTotalPages());
    }
}
```

`backend/src/main/java/com/avnagems/api/catalog/dto/VariantDto.java`:

```java
package com.avnagems.api.catalog.dto;

import java.math.BigDecimal;

public record VariantDto(Long id, String label, BigDecimal mrp, BigDecimal sellingPrice,
                         int discountPercent, int stockQty, String sku, boolean soldOut) {}
```

`backend/src/main/java/com/avnagems/api/catalog/dto/ImageDto.java`:

```java
package com.avnagems.api.catalog.dto;

public record ImageDto(String url, int sortOrder) {}
```

`backend/src/main/java/com/avnagems/api/catalog/dto/CollectionDto.java`:

```java
package com.avnagems.api.catalog.dto;

import com.avnagems.api.catalog.CollectionType;

public record CollectionDto(Long id, String name, String slug,
                            CollectionType collectionType, int sortOrder) {}
```

`backend/src/main/java/com/avnagems/api/catalog/dto/ProductSummary.java`:

```java
package com.avnagems.api.catalog.dto;

import java.math.BigDecimal;

public record ProductSummary(Long id, String name, String slug, String imageUrl,
                             BigDecimal mrp, BigDecimal sellingPrice, int discountPercent,
                             BigDecimal avgRating, int reviewCount,
                             boolean sellingFast, boolean soldOut) {}
```

`backend/src/main/java/com/avnagems/api/catalog/dto/ProductDetail.java`:

```java
package com.avnagems.api.catalog.dto;

import java.math.BigDecimal;
import java.util.List;

public record ProductDetail(Long id, String name, String slug, String description,
                            String certificationLabel, BigDecimal avgRating, int reviewCount,
                            boolean sellingFast, boolean soldOut,
                            List<ImageDto> images, List<VariantDto> variants,
                            List<CollectionDto> collections, List<ProductSummary> related) {}
```

- [ ] **Step 6: Implement `ProductMapper`**

`backend/src/main/java/com/avnagems/api/catalog/ProductMapper.java`:

```java
package com.avnagems.api.catalog;

import com.avnagems.api.catalog.dto.*;
import com.avnagems.api.common.PricingUtil;
import java.math.BigDecimal;
import java.util.Comparator;
import java.util.List;
import org.springframework.stereotype.Component;

@Component
public class ProductMapper {

    public ProductSummary toSummary(Product p) {
        ProductVariant rep = representative(p);
        BigDecimal mrp = rep != null ? rep.getMrp() : BigDecimal.ZERO;
        BigDecimal selling = rep != null ? rep.getSellingPrice() : BigDecimal.ZERO;
        return new ProductSummary(
                p.getId(), p.getName(), p.getSlug(), primaryImageUrl(p),
                mrp, selling, PricingUtil.discountPercent(mrp, selling),
                p.getAvgRating(), p.getReviewCount(),
                p.isSellingFast(), p.getTotalStock() == 0);
    }

    public ProductDetail toDetail(Product p, List<Product> related) {
        List<ImageDto> images = p.getImages().stream()
                .sorted(Comparator.comparingInt(ProductImage::getSortOrder))
                .map(i -> new ImageDto(i.getUrl(), i.getSortOrder()))
                .toList();
        List<VariantDto> variants = p.getVariants().stream()
                .map(v -> new VariantDto(v.getId(), v.getLabel(), v.getMrp(), v.getSellingPrice(),
                        PricingUtil.discountPercent(v.getMrp(), v.getSellingPrice()),
                        v.getStockQty(), v.getSku(), v.getStockQty() == 0))
                .toList();
        List<CollectionDto> collections = p.getCollections().stream()
                .sorted(Comparator.comparingInt(Collection::getSortOrder)
                        .thenComparing(Collection::getName))
                .map(c -> new CollectionDto(c.getId(), c.getName(), c.getSlug(),
                        c.getCollectionType(), c.getSortOrder()))
                .toList();
        List<ProductSummary> relatedSummaries = related.stream().map(this::toSummary).toList();
        return new ProductDetail(
                p.getId(), p.getName(), p.getSlug(), p.getDescription(),
                p.getCertificationLabel(), p.getAvgRating(), p.getReviewCount(),
                p.isSellingFast(), p.getTotalStock() == 0,
                images, variants, collections, relatedSummaries);
    }

    private ProductVariant representative(Product p) {
        return p.getVariants().stream()
                .min(Comparator.comparing(ProductVariant::getSellingPrice))
                .orElse(null);
    }

    private String primaryImageUrl(Product p) {
        return p.getImages().stream()
                .min(Comparator.comparingInt(ProductImage::getSortOrder))
                .map(ProductImage::getUrl)
                .orElse(null);
    }
}
```

- [ ] **Step 7: Run tests to verify they pass**

Run: `cd backend && ./mvnw test -Dtest=ProductMapperTest,PricingUtilTest`
Expected: PASS.

- [ ] **Step 8: Commit**

```bash
git add backend/src/main/java/com/avnagems/api/catalog/dto \
        backend/src/main/java/com/avnagems/api/catalog/ProductMapper.java \
        backend/src/main/java/com/avnagems/api/common/PageResponse.java \
        backend/src/test/java/com/avnagems/api/catalog/ProductMapperTest.java \
        backend/src/test/java/com/avnagems/api/common/PricingUtilTest.java
git commit -m "feat: catalog DTOs and product mapper

Co-Authored-By: Claude Opus 4.8 <noreply@anthropic.com>"
```

---

### Task 4: Product listing API (filter / sort / paginate) + public routes

**Files:**
- Modify: `backend/src/main/java/com/avnagems/api/catalog/ProductRepository.java` (add `search`)
- Create: `backend/src/main/java/com/avnagems/api/catalog/CatalogService.java`
- Create: `backend/src/main/java/com/avnagems/api/catalog/CatalogController.java`
- Modify: `backend/src/main/java/com/avnagems/api/config/SecurityConfig.java` (permit read routes)
- Test: `backend/src/test/java/com/avnagems/api/catalog/ProductListingIT.java`

**Interfaces:**
- Consumes: `ProductRepository`, `CollectionRepository` (Task 2), `ProductMapper`, `PageResponse` (Task 3).
- Produces:
  - `GET /api/products` query params `collection` (slug, optional), `minPrice`, `maxPrice` (optional, on representative price), `inStock` (boolean, default false), `sort` (`newest`|`price_asc`|`price_desc`|`rating`, default `newest`), `page` (0-based, default 0), `size` (default 12, max 48) → `200 PageResponse<ProductSummary>`. Unknown `collection` slug → `404 {code:"COLLECTION_NOT_FOUND"}`.
  - `CatalogService.listProducts(ProductQuery) : PageResponse<ProductSummary>` where `record ProductQuery(String collectionSlug, BigDecimal minPrice, BigDecimal maxPrice, boolean inStock, String sort, int page, int size)`.
  - `ProductRepository.search(Long collectionId, BigDecimal minPrice, BigDecimal maxPrice, boolean inStock, Pageable) : Page<Product>`.
  - `/api/products/**` and `/api/collections/**` become `permitAll` in `SecurityConfig`.

- [ ] **Step 1: Write the failing test**

`backend/src/test/java/com/avnagems/api/catalog/ProductListingIT.java`:

```java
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
```

- [ ] **Step 2: Run test to verify it fails**

Run: `cd backend && ./mvnw test -Dtest=ProductListingIT`
Expected: FAIL — `/api/products` 401 (not yet permitted) / 404 (no controller).

- [ ] **Step 3: Add the `search` query to `ProductRepository`**

Add to `ProductRepository` (imports `org.springframework.data.domain.Page`, `Pageable`, `org.springframework.data.repository.query.Param`, `java.math.BigDecimal`):

```java
    @Query("""
        SELECT p FROM Product p
        WHERE p.active = true
          AND (:collectionId IS NULL OR :collectionId IN
                (SELECT c.id FROM Product pp JOIN pp.collections c WHERE pp = p))
          AND (:minPrice IS NULL OR p.minPrice >= :minPrice)
          AND (:maxPrice IS NULL OR p.minPrice <= :maxPrice)
          AND (:inStock = false OR p.totalStock > 0)
        """)
    Page<Product> search(@Param("collectionId") Long collectionId,
                         @Param("minPrice") BigDecimal minPrice,
                         @Param("maxPrice") BigDecimal maxPrice,
                         @Param("inStock") boolean inStock,
                         Pageable pageable);
```

> Sort is carried by the `Pageable`; `min_price`, `avg_rating`, `review_count`, `id` are all real columns, so no aggregate ordering is needed. N+1 lazy loads of variants/images during mapping are acceptable for v1 catalog sizes — a deferred `@EntityGraph`/batch-size optimization is noted for Phase 6.

- [ ] **Step 4: Implement `CatalogService`**

`backend/src/main/java/com/avnagems/api/catalog/CatalogService.java`:

```java
package com.avnagems.api.catalog;

import com.avnagems.api.catalog.dto.ProductSummary;
import com.avnagems.api.common.ApiException;
import com.avnagems.api.common.PageResponse;
import java.math.BigDecimal;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CatalogService {

    private static final int MAX_PAGE_SIZE = 48;
    private static final int DEFAULT_PAGE_SIZE = 12;
    private static final String CODE_COLLECTION_NOT_FOUND = "COLLECTION_NOT_FOUND";

    private final ProductRepository products;
    private final CollectionRepository collections;
    private final ProductMapper mapper;

    public CatalogService(ProductRepository products, CollectionRepository collections,
                          ProductMapper mapper) {
        this.products = products;
        this.collections = collections;
        this.mapper = mapper;
    }

    public record ProductQuery(String collectionSlug, BigDecimal minPrice, BigDecimal maxPrice,
                               boolean inStock, String sort, int page, int size) {}

    @Transactional(readOnly = true)
    public PageResponse<ProductSummary> listProducts(ProductQuery q) {
        Long collectionId = null;
        if (q.collectionSlug() != null && !q.collectionSlug().isBlank()) {
            collectionId = collections.findBySlug(q.collectionSlug())
                    .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND,
                            CODE_COLLECTION_NOT_FOUND, "No collection with that slug"))
                    .getId();
        }
        Pageable pageable = PageRequest.of(
                Math.max(0, q.page()), clampSize(q.size()), sortFor(q.sort()));
        Page<Product> page = products.search(
                collectionId, q.minPrice(), q.maxPrice(), q.inStock(), pageable);
        return PageResponse.of(page.map(mapper::toSummary));
    }

    private int clampSize(int size) {
        if (size <= 0) return DEFAULT_PAGE_SIZE;
        return Math.min(size, MAX_PAGE_SIZE);
    }

    private Sort sortFor(String sort) {
        return switch (sort == null ? "" : sort) {
            case "price_asc" -> Sort.by("minPrice").ascending();
            case "price_desc" -> Sort.by("minPrice").descending();
            case "rating" -> Sort.by(Sort.Order.desc("avgRating"), Sort.Order.desc("reviewCount"));
            default -> Sort.by("id").descending(); // newest first
        };
    }
}
```

- [ ] **Step 5: Implement `CatalogController`**

`backend/src/main/java/com/avnagems/api/catalog/CatalogController.java`:

```java
package com.avnagems.api.catalog;

import com.avnagems.api.catalog.CatalogService.ProductQuery;
import com.avnagems.api.catalog.dto.ProductSummary;
import com.avnagems.api.common.PageResponse;
import java.math.BigDecimal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class CatalogController {

    private final CatalogService catalog;

    public CatalogController(CatalogService catalog) {
        this.catalog = catalog;
    }

    @GetMapping("/api/products")
    public PageResponse<ProductSummary> list(
            @RequestParam(required = false) String collection,
            @RequestParam(required = false) BigDecimal minPrice,
            @RequestParam(required = false) BigDecimal maxPrice,
            @RequestParam(defaultValue = "false") boolean inStock,
            @RequestParam(defaultValue = "newest") String sort,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "12") int size) {
        return catalog.listProducts(
                new ProductQuery(collection, minPrice, maxPrice, inStock, sort, page, size));
    }
}
```

- [ ] **Step 6: Permit read routes in `SecurityConfig`**

In `SecurityConfig.filterChain`, add read routes to the permitAll matcher (place the new matcher lines immediately after the existing `/api/auth/... , /api/health` permitAll line):

```java
                        .requestMatchers(org.springframework.http.HttpMethod.GET,
                                "/api/products/**", "/api/collections/**").permitAll()
```

The final `authorizeHttpRequests` block should read, in order:

```java
                .authorizeHttpRequests(reqs -> reqs
                        .requestMatchers("/api/auth/register", "/api/auth/login",
                                         "/api/auth/refresh", "/api/health").permitAll()
                        .requestMatchers(org.springframework.http.HttpMethod.GET,
                                "/api/products/**", "/api/collections/**").permitAll()
                        .requestMatchers("/api/admin/**").hasRole("ADMIN")
                        .anyRequest().authenticated())
```

> Only `GET` on the read paths is public; admin writes live under `/api/admin/**` and stay ADMIN-gated. There is no non-GET handler on `/api/products` in this phase, but scoping to GET keeps the rule honest as the surface grows.

- [ ] **Step 7: Run test to verify it passes**

Run: `cd backend && ./mvnw test -Dtest=ProductListingIT`
Expected: PASS (4 tests).

- [ ] **Step 8: Commit**

```bash
git add backend/src/main/java/com/avnagems/api/catalog \
        backend/src/main/java/com/avnagems/api/config/SecurityConfig.java \
        backend/src/test/java/com/avnagems/api/catalog/ProductListingIT.java
git commit -m "feat: public product listing API with filter/sort/pagination

Co-Authored-By: Claude Opus 4.8 <noreply@anthropic.com>"
```

---

### Task 5: Product detail API + related products

**Files:**
- Modify: `backend/src/main/java/com/avnagems/api/catalog/ProductRepository.java` (add `findRelated`)
- Modify: `backend/src/main/java/com/avnagems/api/catalog/CatalogService.java` (add `getProduct`)
- Modify: `backend/src/main/java/com/avnagems/api/catalog/CatalogController.java` (add `GET /api/products/{slug}`)
- Test: `backend/src/test/java/com/avnagems/api/catalog/ProductDetailIT.java`

**Interfaces:**
- Consumes: `ProductRepository.findBySlugAndActiveTrue` (Task 2), `ProductMapper.toDetail` (Task 3).
- Produces:
  - `GET /api/products/{slug}` → `200 ProductDetail`; `404 {code:"PRODUCT_NOT_FOUND"}` for unknown/inactive slug.
  - `CatalogService.getProduct(String slug) : ProductDetail`.
  - `ProductRepository.findRelated(Long productId, Pageable) : List<Product>` — distinct active products sharing any collection, excluding self.

- [ ] **Step 1: Write the failing test**

`backend/src/test/java/com/avnagems/api/catalog/ProductDetailIT.java`:

```java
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
```

- [ ] **Step 2: Run test to verify it fails**

Run: `cd backend && ./mvnw test -Dtest=ProductDetailIT`
Expected: FAIL — `/api/products/main` 404 (no `{slug}` handler).

- [ ] **Step 3: Add `findRelated` to `ProductRepository`**

```java
    @Query("""
        SELECT DISTINCT p FROM Product p JOIN p.collections c
        WHERE p.active = true AND p.id <> :productId
          AND c.id IN (SELECT c2.id FROM Product self JOIN self.collections c2
                       WHERE self.id = :productId)
        """)
    java.util.List<Product> findRelated(@Param("productId") Long productId, Pageable pageable);
```

- [ ] **Step 4: Add `getProduct` to `CatalogService`**

```java
    private static final String CODE_PRODUCT_NOT_FOUND = "PRODUCT_NOT_FOUND";
    private static final int RELATED_LIMIT = 8;

    @Transactional(readOnly = true)
    public com.avnagems.api.catalog.dto.ProductDetail getProduct(String slug) {
        Product product = products.findBySlugAndActiveTrue(slug)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND,
                        CODE_PRODUCT_NOT_FOUND, "No product with that slug"));
        var related = products.findRelated(product.getId(), PageRequest.of(0, RELATED_LIMIT));
        return mapper.toDetail(product, related);
    }
```

- [ ] **Step 5: Add the endpoint to `CatalogController`**

```java
    @GetMapping("/api/products/{slug}")
    public com.avnagems.api.catalog.dto.ProductDetail get(
            @org.springframework.web.bind.annotation.PathVariable String slug) {
        return catalog.getProduct(slug);
    }
```

- [ ] **Step 6: Run test to verify it passes**

Run: `cd backend && ./mvnw test -Dtest=ProductDetailIT`
Expected: PASS (3 tests).

- [ ] **Step 7: Commit**

```bash
git add backend/src/main/java/com/avnagems/api/catalog \
        backend/src/test/java/com/avnagems/api/catalog/ProductDetailIT.java
git commit -m "feat: product detail API with related products

Co-Authored-By: Claude Opus 4.8 <noreply@anthropic.com>"
```

---

### Task 6: Collections API (rails list + collection detail)

**Files:**
- Create: `backend/src/main/java/com/avnagems/api/catalog/dto/CollectionDetailResponse.java`
- Modify: `backend/src/main/java/com/avnagems/api/catalog/CatalogService.java` (add `listCollections`, `getCollection`)
- Modify: `backend/src/main/java/com/avnagems/api/catalog/CatalogController.java` (add endpoints)
- Test: `backend/src/test/java/com/avnagems/api/catalog/CollectionApiIT.java`

**Interfaces:**
- Consumes: `CollectionRepository.findByActiveTrueOrderBySortOrderAscNameAsc` / `findBySlug` (Task 2), `CatalogService.listProducts` (Task 4), `ProductMapper` (Task 3).
- Produces:
  - `GET /api/collections` → `200 List<CollectionDto>` (all active, sorted). The storefront groups these by `collectionType` for the home rails.
  - `GET /api/collections/{slug}` query params `sort`, `page`, `size` (same semantics as `/api/products`) → `200 CollectionDetailResponse`; `404 {code:"COLLECTION_NOT_FOUND"}` for unknown slug.
  - `record CollectionDetailResponse(CollectionDto collection, PageResponse<ProductSummary> products)`.

- [ ] **Step 1: Write the failing test**

`backend/src/test/java/com/avnagems/api/catalog/CollectionApiIT.java`:

```java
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
}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `cd backend && ./mvnw test -Dtest=CollectionApiIT`
Expected: FAIL — `/api/collections` 404 (no handler).

- [ ] **Step 3: Create `CollectionDetailResponse`**

`backend/src/main/java/com/avnagems/api/catalog/dto/CollectionDetailResponse.java`:

```java
package com.avnagems.api.catalog.dto;

import com.avnagems.api.common.PageResponse;

public record CollectionDetailResponse(CollectionDto collection,
                                       PageResponse<ProductSummary> products) {}
```

- [ ] **Step 4: Add service methods to `CatalogService`**

```java
    @Transactional(readOnly = true)
    public java.util.List<com.avnagems.api.catalog.dto.CollectionDto> listCollections() {
        return collections.findByActiveTrueOrderBySortOrderAscNameAsc().stream()
                .map(c -> new com.avnagems.api.catalog.dto.CollectionDto(
                        c.getId(), c.getName(), c.getSlug(),
                        c.getCollectionType(), c.getSortOrder()))
                .toList();
    }

    @Transactional(readOnly = true)
    public com.avnagems.api.catalog.dto.CollectionDetailResponse getCollection(
            String slug, String sort, int page, int size) {
        Collection c = collections.findBySlug(slug)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND,
                        CODE_COLLECTION_NOT_FOUND, "No collection with that slug"));
        var products = listProducts(new ProductQuery(slug, null, null, false, sort, page, size));
        var dto = new com.avnagems.api.catalog.dto.CollectionDto(
                c.getId(), c.getName(), c.getSlug(), c.getCollectionType(), c.getSortOrder());
        return new com.avnagems.api.catalog.dto.CollectionDetailResponse(dto, products);
    }
```

- [ ] **Step 5: Add endpoints to `CatalogController`**

```java
    @GetMapping("/api/collections")
    public java.util.List<com.avnagems.api.catalog.dto.CollectionDto> collections() {
        return catalog.listCollections();
    }

    @GetMapping("/api/collections/{slug}")
    public com.avnagems.api.catalog.dto.CollectionDetailResponse collection(
            @org.springframework.web.bind.annotation.PathVariable String slug,
            @RequestParam(defaultValue = "newest") String sort,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "12") int size) {
        return catalog.getCollection(slug, sort, page, size);
    }
```

- [ ] **Step 6: Run test to verify it passes**

Run: `cd backend && ./mvnw test -Dtest=CollectionApiIT`
Expected: PASS (3 tests).

- [ ] **Step 7: Commit**

```bash
git add backend/src/main/java/com/avnagems/api/catalog \
        backend/src/test/java/com/avnagems/api/catalog/CollectionApiIT.java
git commit -m "feat: collections API (list + collection detail with products)

Co-Authored-By: Claude Opus 4.8 <noreply@anthropic.com>"
```

---

### Task 7: Admin product create/update API

**Files:**
- Create: `backend/src/main/java/com/avnagems/api/catalog/dto/ProductWriteRequest.java`
- Create: `backend/src/main/java/com/avnagems/api/catalog/admin/AdminCatalogService.java`
- Create: `backend/src/main/java/com/avnagems/api/catalog/admin/AdminCatalogController.java`
- Test: `backend/src/test/java/com/avnagems/api/catalog/admin/AdminProductIT.java`

**Interfaces:**
- Consumes: `ProductRepository`, `CollectionRepository` (Task 2), `ProductMapper` (Task 3).
- Produces:
  - `POST /api/admin/products` body `ProductWriteRequest` → `201 ProductDetail`. Errors: `409 {code:"SLUG_TAKEN"}`, `409 {code:"SKU_TAKEN"}`, `400 {code:"UNKNOWN_COLLECTION"}`, `400 {code:"VALIDATION_ERROR"}` (bean validation, incl. `sellingPrice <= mrp` via `@AssertTrue`), all ADMIN-only (`403` for CUSTOMER).
  - `PUT /api/admin/products/{id}` body `ProductWriteRequest` → `200 ProductDetail` (full replace of variants/images/collection links); `404 {code:"PRODUCT_NOT_FOUND"}`.
  - `record ProductWriteRequest(...)` with nested `VariantWrite`, `ImageWrite` (see Step 3).
  - `AdminCatalogService.create(ProductWriteRequest) : ProductDetail`, `update(Long id, ProductWriteRequest) : ProductDetail`.

- [ ] **Step 1: Write the failing test**

`backend/src/test/java/com/avnagems/api/catalog/admin/AdminProductIT.java`:

```java
package com.avnagems.api.catalog.admin;

import com.avnagems.api.AbstractIntegrationTest;
import com.avnagems.api.auth.Role;
import com.avnagems.api.auth.User;
import com.avnagems.api.auth.UserRepository;
import com.avnagems.api.auth.JwtService;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.*;

import static org.assertj.core.api.Assertions.assertThat;

class AdminProductIT extends AbstractIntegrationTest {

    @Autowired TestRestTemplate rest;
    @Autowired UserRepository users;
    @Autowired JwtService jwt;

    private String adminToken;
    private String customerToken;

    private String tokenFor(String email, Role role) {
        User u = new User();
        u.setName("U"); u.setEmail(email); u.setPhone("9999999999");
        u.setPasswordHash("$2a$10$abcdefghijklmnopqrstuv"); u.setRole(role);
        users.save(u);
        return jwt.issueAccessToken(u.getId(), email, role);
    }

    private HttpEntity<Map<String, Object>> body(Map<String, Object> b, String token) {
        HttpHeaders h = new HttpHeaders();
        h.setContentType(MediaType.APPLICATION_JSON);
        if (token != null) h.setBearerAuth(token);
        return new HttpEntity<>(b, h);
    }

    private Map<String, Object> validProduct(String slug, String sku) {
        return Map.of(
                "name", "Admin Product", "slug", slug,
                "description", "d", "certificationLabel", "Lab Certified",
                "sellingFast", true, "active", true,
                "collectionSlugs", List.of(),
                "images", List.of(Map.of("url", "x.jpg", "sortOrder", 0)),
                "variants", List.of(Map.of("label", "std", "mrp", 1000,
                        "sellingPrice", 800, "stockQty", 5, "sku", sku)));
    }

    @BeforeEach
    void setUp() {
        users.deleteAll();
        adminToken = tokenFor("admin@avnagems.in", Role.ADMIN);
        customerToken = tokenFor("cust@avnagems.in", Role.CUSTOMER);
    }

    @Test
    void adminCreatesProduct() {
        ResponseEntity<Map> res = rest.exchange("/api/admin/products", HttpMethod.POST,
                body(validProduct("admin-prod", "AP-1"), adminToken), Map.class);
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(res.getBody().get("slug")).isEqualTo("admin-prod");
        assertThat((List<?>) res.getBody().get("variants")).hasSize(1);
    }

    @Test
    void customerForbidden() {
        ResponseEntity<Map> res = rest.exchange("/api/admin/products", HttpMethod.POST,
                body(validProduct("x", "X-1"), customerToken), Map.class);
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
    }

    @Test
    void duplicateSlugReturns409() {
        rest.exchange("/api/admin/products", HttpMethod.POST,
                body(validProduct("dup", "DUP-1"), adminToken), Map.class);
        ResponseEntity<Map> res = rest.exchange("/api/admin/products", HttpMethod.POST,
                body(validProduct("dup", "DUP-2"), adminToken), Map.class);
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(res.getBody().get("code")).isEqualTo("SLUG_TAKEN");
    }

    @Test
    void sellingPriceAboveMrpReturns400() {
        Map<String, Object> bad = Map.of(
                "name", "Bad", "slug", "bad", "sellingFast", false, "active", true,
                "collectionSlugs", List.of(), "images", List.of(),
                "variants", List.of(Map.of("label", "std", "mrp", 500,
                        "sellingPrice", 900, "stockQty", 1, "sku", "BAD-1")));
        ResponseEntity<Map> res = rest.exchange("/api/admin/products", HttpMethod.POST,
                body(bad, adminToken), Map.class);
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(res.getBody().get("code")).isEqualTo("VALIDATION_ERROR");
    }

    @Test
    void unknownCollectionReturns400() {
        Map<String, Object> b = new java.util.HashMap<>(validProduct("coll-prod", "CP-1"));
        b.put("collectionSlugs", List.of("does-not-exist"));
        ResponseEntity<Map> res = rest.exchange("/api/admin/products", HttpMethod.POST,
                body(b, adminToken), Map.class);
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(res.getBody().get("code")).isEqualTo("UNKNOWN_COLLECTION");
    }

    @Test
    void updateReplacesVariants() {
        Map created = rest.exchange("/api/admin/products", HttpMethod.POST,
                body(validProduct("upd", "UPD-1"), adminToken), Map.class).getBody();
        Integer id = (Integer) created.get("id");

        Map<String, Object> update = new java.util.HashMap<>(validProduct("upd", "UPD-2"));
        update.put("variants", List.of(
                Map.of("label", "new", "mrp", 2000, "sellingPrice", 1500, "stockQty", 9, "sku", "UPD-2")));
        ResponseEntity<Map> res = rest.exchange("/api/admin/products/" + id, HttpMethod.PUT,
                body(update, adminToken), Map.class);
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.OK);
        List<Map> variants = (List<Map>) res.getBody().get("variants");
        assertThat(variants).hasSize(1);
        assertThat(variants.get(0).get("sku")).isEqualTo("UPD-2");
    }
}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `cd backend && ./mvnw test -Dtest=AdminProductIT`
Expected: FAIL — `/api/admin/products` has no handler (403/404).

- [ ] **Step 3: Create `ProductWriteRequest`**

`backend/src/main/java/com/avnagems/api/catalog/dto/ProductWriteRequest.java`:

```java
package com.avnagems.api.catalog.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.util.List;

public record ProductWriteRequest(
        @NotBlank @Size(max = 200) String name,
        @NotBlank @Pattern(regexp = "^[a-z0-9-]+$") @Size(max = 200) String slug,
        String description,
        @Size(max = 120) String certificationLabel,
        boolean sellingFast,
        boolean active,
        List<@Pattern(regexp = "^[a-z0-9-]+$") String> collectionSlugs,
        @Valid List<ImageWrite> images,
        @NotEmpty @Valid List<VariantWrite> variants) {

    public record VariantWrite(
            @NotBlank @Size(max = 120) String label,
            @NotNull @DecimalMin("0.0") BigDecimal mrp,
            @NotNull @DecimalMin("0.0") BigDecimal sellingPrice,
            @NotNull @Min(0) Integer stockQty,
            @NotBlank @Size(max = 80) String sku) {

        @AssertTrue(message = "sellingPrice must be <= mrp")
        public boolean isPriceValid() {
            return mrp == null || sellingPrice == null || sellingPrice.compareTo(mrp) <= 0;
        }
    }

    public record ImageWrite(@NotBlank @Size(max = 500) String url, int sortOrder) {}
}
```

- [ ] **Step 4: Implement `AdminCatalogService`**

`backend/src/main/java/com/avnagems/api/catalog/admin/AdminCatalogService.java`:

```java
package com.avnagems.api.catalog.admin;

import com.avnagems.api.catalog.*;
import com.avnagems.api.catalog.dto.ProductDetail;
import com.avnagems.api.catalog.dto.ProductWriteRequest;
import com.avnagems.api.catalog.dto.ProductWriteRequest.ImageWrite;
import com.avnagems.api.catalog.dto.ProductWriteRequest.VariantWrite;
import com.avnagems.api.common.ApiException;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AdminCatalogService {

    private static final String CODE_SLUG_TAKEN = "SLUG_TAKEN";
    private static final String CODE_SKU_TAKEN = "SKU_TAKEN";
    private static final String CODE_UNKNOWN_COLLECTION = "UNKNOWN_COLLECTION";
    private static final String CODE_PRODUCT_NOT_FOUND = "PRODUCT_NOT_FOUND";

    private final ProductRepository products;
    private final CollectionRepository collections;
    private final ProductMapper mapper;

    public AdminCatalogService(ProductRepository products, CollectionRepository collections,
                               ProductMapper mapper) {
        this.products = products;
        this.collections = collections;
        this.mapper = mapper;
    }

    @Transactional
    public ProductDetail create(ProductWriteRequest req) {
        if (products.existsBySlug(req.slug())) {
            throw new ApiException(HttpStatus.CONFLICT, CODE_SLUG_TAKEN, "Slug already in use");
        }
        for (VariantWrite v : req.variants()) {
            if (products.existsByVariantsSku(v.sku())) {
                throw new ApiException(HttpStatus.CONFLICT, CODE_SKU_TAKEN,
                        "SKU already in use: " + v.sku());
            }
        }
        Product p = new Product();
        apply(p, req);
        products.save(p);
        return mapper.toDetail(p, List.of());
    }

    @Transactional
    public ProductDetail update(Long id, ProductWriteRequest req) {
        Product p = products.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND,
                        CODE_PRODUCT_NOT_FOUND, "No product with that id"));
        if (!p.getSlug().equals(req.slug()) && products.existsBySlug(req.slug())) {
            throw new ApiException(HttpStatus.CONFLICT, CODE_SLUG_TAKEN, "Slug already in use");
        }
        Set<String> currentSkus = new HashSet<>();
        p.getVariants().forEach(v -> currentSkus.add(v.getSku()));
        for (VariantWrite v : req.variants()) {
            if (!currentSkus.contains(v.sku()) && products.existsByVariantsSku(v.sku())) {
                throw new ApiException(HttpStatus.CONFLICT, CODE_SKU_TAKEN,
                        "SKU already in use: " + v.sku());
            }
        }
        p.clearVariants();
        p.clearImages();
        p.getCollections().clear();
        apply(p, req);
        return mapper.toDetail(p, List.of());
    }

    /** Copy request fields onto the product graph and recompute denormalized read fields. */
    private void apply(Product p, ProductWriteRequest req) {
        p.setName(req.name());
        p.setSlug(req.slug());
        p.setDescription(req.description());
        p.setCertificationLabel(req.certificationLabel());
        p.setSellingFast(req.sellingFast());
        p.setActive(req.active());
        for (VariantWrite v : req.variants()) {
            ProductVariant variant = new ProductVariant();
            variant.setLabel(v.label());
            variant.setMrp(v.mrp());
            variant.setSellingPrice(v.sellingPrice());
            variant.setStockQty(v.stockQty());
            variant.setSku(v.sku());
            p.addVariant(variant);
        }
        if (req.images() != null) {
            for (ImageWrite i : req.images()) {
                ProductImage image = new ProductImage();
                image.setUrl(i.url());
                image.setSortOrder(i.sortOrder());
                p.addImage(image);
            }
        }
        if (req.collectionSlugs() != null) {
            for (String slug : req.collectionSlugs()) {
                Collection c = collections.findBySlug(slug)
                        .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST,
                                CODE_UNKNOWN_COLLECTION, "Unknown collection: " + slug));
                p.getCollections().add(c);
            }
        }
        p.recomputeDenormalized();
    }
}
```

- [ ] **Step 5: Implement `AdminCatalogController`**

`backend/src/main/java/com/avnagems/api/catalog/admin/AdminCatalogController.java`:

```java
package com.avnagems.api.catalog.admin;

import com.avnagems.api.catalog.dto.ProductDetail;
import com.avnagems.api.catalog.dto.ProductWriteRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/admin/products")
public class AdminCatalogController {

    private final AdminCatalogService admin;

    public AdminCatalogController(AdminCatalogService admin) {
        this.admin = admin;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ProductDetail create(@Valid @RequestBody ProductWriteRequest req) {
        return admin.create(req);
    }

    @PutMapping("/{id}")
    public ProductDetail update(@PathVariable Long id,
                                @Valid @RequestBody ProductWriteRequest req) {
        return admin.update(id, req);
    }
}
```

- [ ] **Step 6: Run test to verify it passes**

Run: `cd backend && ./mvnw test -Dtest=AdminProductIT`
Expected: PASS (6 tests).

- [ ] **Step 7: Commit**

```bash
git add backend/src/main/java/com/avnagems/api/catalog \
        backend/src/test/java/com/avnagems/api/catalog/admin/AdminProductIT.java
git commit -m "feat: admin product create/update API

Co-Authored-By: Claude Opus 4.8 <noreply@anthropic.com>"
```

---

### Task 8: Admin collection create/update API

**Files:**
- Create: `backend/src/main/java/com/avnagems/api/catalog/dto/CollectionWriteRequest.java`
- Modify: `backend/src/main/java/com/avnagems/api/catalog/admin/AdminCatalogService.java` (add collection methods)
- Create: `backend/src/main/java/com/avnagems/api/catalog/admin/AdminCollectionController.java`
- Test: `backend/src/test/java/com/avnagems/api/catalog/admin/AdminCollectionIT.java`

**Interfaces:**
- Consumes: `CollectionRepository` (Task 2).
- Produces:
  - `POST /api/admin/collections` body `CollectionWriteRequest` → `201 CollectionDto`; `409 {code:"SLUG_TAKEN"}`; `400 VALIDATION_ERROR`; ADMIN-only.
  - `PUT /api/admin/collections/{id}` → `200 CollectionDto`; `404 {code:"COLLECTION_NOT_FOUND"}`.
  - `record CollectionWriteRequest(@NotBlank name, @Pattern slug, CollectionType collectionType, int sortOrder, boolean active)`.
  - `AdminCatalogService.createCollection(...)`, `updateCollection(...)`.

- [ ] **Step 1: Write the failing test**

`backend/src/test/java/com/avnagems/api/catalog/admin/AdminCollectionIT.java`:

```java
package com.avnagems.api.catalog.admin;

import com.avnagems.api.AbstractIntegrationTest;
import com.avnagems.api.auth.JwtService;
import com.avnagems.api.auth.Role;
import com.avnagems.api.auth.User;
import com.avnagems.api.auth.UserRepository;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.*;

import static org.assertj.core.api.Assertions.assertThat;

class AdminCollectionIT extends AbstractIntegrationTest {

    @Autowired TestRestTemplate rest;
    @Autowired UserRepository users;
    @Autowired JwtService jwt;

    private String adminToken;

    private HttpEntity<Map<String, Object>> body(Map<String, Object> b) {
        HttpHeaders h = new HttpHeaders();
        h.setContentType(MediaType.APPLICATION_JSON);
        h.setBearerAuth(adminToken);
        return new HttpEntity<>(b, h);
    }

    @BeforeEach
    void setUp() {
        users.deleteAll();
        User u = new User();
        u.setName("A"); u.setEmail("admin2@avnagems.in"); u.setPhone("9999999999");
        u.setPasswordHash("$2a$10$abcdefghijklmnopqrstuv"); u.setRole(Role.ADMIN);
        users.save(u);
        adminToken = jwt.issueAccessToken(u.getId(), "admin2@avnagems.in", Role.ADMIN);
    }

    @Test
    void createsCollection() {
        ResponseEntity<Map> res = rest.exchange("/api/admin/collections", HttpMethod.POST,
                body(Map.of("name", "Taurus", "slug", "taurus",
                        "collectionType", "ZODIAC", "sortOrder", 3, "active", true)),
                Map.class);
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(res.getBody().get("slug")).isEqualTo("taurus");
        assertThat(res.getBody().get("collectionType")).isEqualTo("ZODIAC");
    }

    @Test
    void duplicateSlugReturns409() {
        body(Map.of("name", "Aries", "slug", "aries",
                "collectionType", "ZODIAC", "sortOrder", 1, "active", true));
        rest.exchange("/api/admin/collections", HttpMethod.POST,
                body(Map.of("name", "Aries", "slug", "aries",
                        "collectionType", "ZODIAC", "sortOrder", 1, "active", true)), Map.class);
        ResponseEntity<Map> res = rest.exchange("/api/admin/collections", HttpMethod.POST,
                body(Map.of("name", "Aries 2", "slug", "aries",
                        "collectionType", "ZODIAC", "sortOrder", 2, "active", true)), Map.class);
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(res.getBody().get("code")).isEqualTo("SLUG_TAKEN");
    }

    @Test
    void updatesCollection() {
        Map created = rest.exchange("/api/admin/collections", HttpMethod.POST,
                body(Map.of("name", "Gem", "slug", "gem",
                        "collectionType", "CURATED", "sortOrder", 5, "active", true)),
                Map.class).getBody();
        Integer id = (Integer) created.get("id");
        ResponseEntity<Map> res = rest.exchange("/api/admin/collections/" + id, HttpMethod.PUT,
                body(Map.of("name", "Gem Renamed", "slug", "gem",
                        "collectionType", "CURATED", "sortOrder", 5, "active", false)),
                Map.class);
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(res.getBody().get("name")).isEqualTo("Gem Renamed");
    }
}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `cd backend && ./mvnw test -Dtest=AdminCollectionIT`
Expected: FAIL — no `/api/admin/collections` handler.

- [ ] **Step 3: Create `CollectionWriteRequest`**

`backend/src/main/java/com/avnagems/api/catalog/dto/CollectionWriteRequest.java`:

```java
package com.avnagems.api.catalog.dto;

import com.avnagems.api.catalog.CollectionType;
import jakarta.validation.constraints.*;

public record CollectionWriteRequest(
        @NotBlank @Size(max = 120) String name,
        @NotBlank @Pattern(regexp = "^[a-z0-9-]+$") @Size(max = 160) String slug,
        @NotNull CollectionType collectionType,
        int sortOrder,
        boolean active) {}
```

- [ ] **Step 4: Add collection methods to `AdminCatalogService`**

```java
    private static final String CODE_COLLECTION_NOT_FOUND = "COLLECTION_NOT_FOUND";

    @Transactional
    public com.avnagems.api.catalog.dto.CollectionDto createCollection(
            com.avnagems.api.catalog.dto.CollectionWriteRequest req) {
        if (collections.existsBySlug(req.slug())) {
            throw new ApiException(HttpStatus.CONFLICT, CODE_SLUG_TAKEN, "Slug already in use");
        }
        Collection c = new Collection();
        applyCollection(c, req);
        collections.save(c);
        return toDto(c);
    }

    @Transactional
    public com.avnagems.api.catalog.dto.CollectionDto updateCollection(
            Long id, com.avnagems.api.catalog.dto.CollectionWriteRequest req) {
        Collection c = collections.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND,
                        CODE_COLLECTION_NOT_FOUND, "No collection with that id"));
        if (!c.getSlug().equals(req.slug()) && collections.existsBySlug(req.slug())) {
            throw new ApiException(HttpStatus.CONFLICT, CODE_SLUG_TAKEN, "Slug already in use");
        }
        applyCollection(c, req);
        return toDto(c);
    }

    private void applyCollection(Collection c,
                                 com.avnagems.api.catalog.dto.CollectionWriteRequest req) {
        c.setName(req.name());
        c.setSlug(req.slug());
        c.setCollectionType(req.collectionType());
        c.setSortOrder(req.sortOrder());
        c.setActive(req.active());
    }

    private com.avnagems.api.catalog.dto.CollectionDto toDto(Collection c) {
        return new com.avnagems.api.catalog.dto.CollectionDto(
                c.getId(), c.getName(), c.getSlug(), c.getCollectionType(), c.getSortOrder());
    }
```

- [ ] **Step 5: Implement `AdminCollectionController`**

`backend/src/main/java/com/avnagems/api/catalog/admin/AdminCollectionController.java`:

```java
package com.avnagems.api.catalog.admin;

import com.avnagems.api.catalog.dto.CollectionDto;
import com.avnagems.api.catalog.dto.CollectionWriteRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/admin/collections")
public class AdminCollectionController {

    private final AdminCatalogService admin;

    public AdminCollectionController(AdminCatalogService admin) {
        this.admin = admin;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public CollectionDto create(@Valid @RequestBody CollectionWriteRequest req) {
        return admin.createCollection(req);
    }

    @PutMapping("/{id}")
    public CollectionDto update(@PathVariable Long id,
                                @Valid @RequestBody CollectionWriteRequest req) {
        return admin.updateCollection(id, req);
    }
}
```

- [ ] **Step 6: Run test to verify it passes**

Run: `cd backend && ./mvnw test -Dtest=AdminCollectionIT`
Expected: PASS (3 tests).

- [ ] **Step 7: Commit**

```bash
git add backend/src/main/java/com/avnagems/api/catalog \
        backend/src/test/java/com/avnagems/api/catalog/admin/AdminCollectionIT.java
git commit -m "feat: admin collection create/update API

Co-Authored-By: Claude Opus 4.8 <noreply@anthropic.com>"
```

---

### Task 9: Dev-profile catalog seeder

**Files:**
- Create: `backend/src/main/java/com/avnagems/api/catalog/DevCatalogSeeder.java`
- Test: `backend/src/test/java/com/avnagems/api/catalog/DevCatalogSeederIT.java`

**Interfaces:**
- Consumes: `ProductRepository`, `CollectionRepository` (Task 2).
- Produces: on startup under the `dev` profile, if `products` is empty, inserts a handful of collections (STONE/PURPOSE/ZODIAC) and products (with variants/images/links). Idempotent: never inserts when products already exist. Gives the storefront something to render in a live smoke.

- [ ] **Step 1: Write the failing test**

`backend/src/test/java/com/avnagems/api/catalog/DevCatalogSeederIT.java`:

```java
package com.avnagems.api.catalog;

import com.avnagems.api.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;

@ActiveProfiles("dev")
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
```

- [ ] **Step 2: Run test to verify it fails**

Run: `cd backend && ./mvnw test -Dtest=DevCatalogSeederIT`
Expected: FAIL — no seeder; product count is 0.

- [ ] **Step 3: Implement `DevCatalogSeeder`**

`backend/src/main/java/com/avnagems/api/catalog/DevCatalogSeeder.java`:

```java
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
```

- [ ] **Step 4: Run test to verify it passes**

Run: `cd backend && ./mvnw test -Dtest=DevCatalogSeederIT`
Expected: PASS.

- [ ] **Step 5: Run the whole backend suite**

Run: `cd backend && ./mvnw test`
Expected: all tests pass (Phase 1 + Phase 2 backend). If total wall-time is long, that's expected under `reuseForks=false`.

- [ ] **Step 6: Commit**

```bash
git add backend/src/main/java/com/avnagems/api/catalog/DevCatalogSeeder.java \
        backend/src/test/java/com/avnagems/api/catalog/DevCatalogSeederIT.java
git commit -m "feat: dev-profile catalog seeder

Co-Authored-By: Claude Opus 4.8 <noreply@anthropic.com>"
```

---

### Task 10: Frontend catalog API client + types + format helper

**Files:**
- Create: `frontend/src/api/catalog.ts`
- Create: `frontend/src/lib/format.ts`
- Test: `frontend/src/api/catalog.test.ts`
- Test: `frontend/src/lib/format.test.ts`

**Interfaces:**
- Consumes: the Phase 1 `api<T>` client (`frontend/src/api/client.ts`).
- Produces:
  - Types `CollectionType`, `ProductSummary`, `VariantDto`, `ImageDto`, `CollectionDto`, `ProductDetail`, `CollectionDetailResponse`, `PageResponse<T>`, `ProductListParams` — field-for-field matches of the backend DTOs (money fields are `number`; JSON serializes `BigDecimal` as a number).
  - Functions `listProducts(params?)`, `getProduct(slug)`, `listCollections()`, `getCollection(slug, params?)`.
  - `formatInr(amount: number): string` (Indian grouping, no paise) and `hasDiscount(percent: number): boolean`.

- [ ] **Step 1: Write the failing format test**

`frontend/src/lib/format.test.ts`:

```ts
import { describe, expect, it } from 'vitest'
import { formatInr, hasDiscount } from './format'

describe('formatInr', () => {
  it('formats with Indian grouping and no paise', () => {
    expect(formatInr(1499)).toBe('₹1,499')
    expect(formatInr(149900)).toBe('₹1,49,900')
    expect(formatInr(0)).toBe('₹0')
  })
})

describe('hasDiscount', () => {
  it('is true only for positive percentages', () => {
    expect(hasDiscount(25)).toBe(true)
    expect(hasDiscount(0)).toBe(false)
  })
})
```

- [ ] **Step 2: Run it to verify it fails**

Run: `cd frontend && npm test -- format`
Expected: FAIL — `./format` module not found.

- [ ] **Step 3: Implement `format.ts`**

`frontend/src/lib/format.ts`:

```ts
const inr = new Intl.NumberFormat('en-IN', {
  style: 'currency',
  currency: 'INR',
  maximumFractionDigits: 0,
})

export function formatInr(amount: number): string {
  return inr.format(amount)
}

export function hasDiscount(percent: number): boolean {
  return percent > 0
}
```

- [ ] **Step 4: Write the failing catalog client test**

`frontend/src/api/catalog.test.ts`:

```ts
import { afterEach, describe, expect, it, vi } from 'vitest'
import { getProduct, listProducts } from './catalog'

function mockJson(body: unknown) {
  return Promise.resolve({
    ok: true,
    status: 200,
    json: () => Promise.resolve(body),
  } as Response)
}

afterEach(() => {
  vi.restoreAllMocks()
  localStorage.clear()
})

describe('listProducts', () => {
  it('builds a query string from params and returns the page', async () => {
    const fetchSpy = vi.spyOn(globalThis, 'fetch').mockReturnValue(
      mockJson({ content: [], page: 0, size: 12, totalElements: 0, totalPages: 0 }),
    )
    await listProducts({ collection: 'love', sort: 'price_asc', inStock: true, page: 1 })
    const url = fetchSpy.mock.calls[0][0] as string
    expect(url).toContain('/api/products?')
    expect(url).toContain('collection=love')
    expect(url).toContain('sort=price_asc')
    expect(url).toContain('inStock=true')
    expect(url).toContain('page=1')
  })

  it('omits undefined params', async () => {
    const fetchSpy = vi.spyOn(globalThis, 'fetch').mockReturnValue(
      mockJson({ content: [], page: 0, size: 12, totalElements: 0, totalPages: 0 }),
    )
    await listProducts()
    const url = fetchSpy.mock.calls[0][0] as string
    expect(url).not.toContain('collection=')
    expect(url).not.toContain('undefined')
  })
})

describe('getProduct', () => {
  it('requests the slug path', async () => {
    const fetchSpy = vi.spyOn(globalThis, 'fetch').mockReturnValue(
      mockJson({ id: 1, slug: 'rose', variants: [], images: [], collections: [], related: [] }),
    )
    const p = await getProduct('rose')
    expect(fetchSpy.mock.calls[0][0]).toBe('/api/products/rose')
    expect(p.slug).toBe('rose')
  })
})
```

> `localStorage` exists because `catalog.test.ts` needs a DOM-ish global. Add `// @vitest-environment jsdom` as the FIRST line of this file so it runs under jsdom while the Phase 1 `client.test.ts` stays on the global `node` env. jsdom is installed in Task 11; if running Task 10 in isolation first, either run Task 11's install step now or temporarily stub `localStorage`.

Add this as line 1 of `catalog.test.ts`:

```ts
// @vitest-environment jsdom
```

- [ ] **Step 5: Run it to verify it fails**

Run: `cd frontend && npm test -- catalog`
Expected: FAIL — `./catalog` module not found.

- [ ] **Step 6: Implement `catalog.ts`**

`frontend/src/api/catalog.ts`:

```ts
import { api } from './client'

export type CollectionType = 'STONE' | 'PURPOSE' | 'ZODIAC' | 'CURATED'

export interface PageResponse<T> {
  content: T[]
  page: number
  size: number
  totalElements: number
  totalPages: number
}

export interface ProductSummary {
  id: number
  name: string
  slug: string
  imageUrl: string | null
  mrp: number
  sellingPrice: number
  discountPercent: number
  avgRating: number
  reviewCount: number
  sellingFast: boolean
  soldOut: boolean
}

export interface VariantDto {
  id: number
  label: string
  mrp: number
  sellingPrice: number
  discountPercent: number
  stockQty: number
  sku: string
  soldOut: boolean
}

export interface ImageDto {
  url: string
  sortOrder: number
}

export interface CollectionDto {
  id: number
  name: string
  slug: string
  collectionType: CollectionType
  sortOrder: number
}

export interface ProductDetail {
  id: number
  name: string
  slug: string
  description: string | null
  certificationLabel: string | null
  avgRating: number
  reviewCount: number
  sellingFast: boolean
  soldOut: boolean
  images: ImageDto[]
  variants: VariantDto[]
  collections: CollectionDto[]
  related: ProductSummary[]
}

export interface CollectionDetailResponse {
  collection: CollectionDto
  products: PageResponse<ProductSummary>
}

export interface ProductListParams {
  collection?: string
  minPrice?: number
  maxPrice?: number
  inStock?: boolean
  sort?: 'newest' | 'price_asc' | 'price_desc' | 'rating'
  page?: number
  size?: number
}

function queryString(params: Record<string, unknown>): string {
  const parts: string[] = []
  for (const [key, value] of Object.entries(params)) {
    if (value !== undefined && value !== null && value !== '') {
      parts.push(`${encodeURIComponent(key)}=${encodeURIComponent(String(value))}`)
    }
  }
  return parts.length ? `?${parts.join('&')}` : ''
}

export function listProducts(params: ProductListParams = {}): Promise<PageResponse<ProductSummary>> {
  return api<PageResponse<ProductSummary>>(`/api/products${queryString({ ...params })}`)
}

export function getProduct(slug: string): Promise<ProductDetail> {
  return api<ProductDetail>(`/api/products/${slug}`)
}

export function listCollections(): Promise<CollectionDto[]> {
  return api<CollectionDto[]>('/api/collections')
}

export function getCollection(
  slug: string,
  params: Omit<ProductListParams, 'collection'> = {},
): Promise<CollectionDetailResponse> {
  return api<CollectionDetailResponse>(`/api/collections/${slug}${queryString({ ...params })}`)
}
```

- [ ] **Step 7: Run both tests to verify they pass**

Run: `cd frontend && npm test -- catalog format`
Expected: PASS. (If `catalog.test.ts` errors on `localStorage`, complete Task 11 Step 1's install first — jsdom is required.)

- [ ] **Step 8: Commit**

```bash
git add frontend/src/api/catalog.ts frontend/src/lib \
        frontend/src/api/catalog.test.ts
git commit -m "feat(frontend): catalog API client, types, INR formatter

Co-Authored-By: Claude Opus 4.8 <noreply@anthropic.com>"
```

---

### Task 11: ProductCard + Rating components (+ test tooling)

**Files:**
- Modify: `frontend/package.json` (add test-library devDeps)
- Create: `frontend/src/components/Rating.tsx`
- Create: `frontend/src/components/ProductCard.tsx`
- Create: `frontend/src/components/catalog.css`
- Test: `frontend/src/components/ProductCard.test.tsx`

**Interfaces:**
- Consumes: `ProductSummary` (Task 10), `formatInr`/`hasDiscount` (Task 10).
- Produces:
  - `<Rating value={number} count={number} />` — renders `★ 4.5 (12)`; renders nothing when `count === 0`.
  - `<ProductCard product={ProductSummary} />` — image, name, `★`, strike-through MRP + selling price + `N% OFF` badge (only when discounted), `Selling Fast` / `Sold Out` badge; whole card links to `/products/{slug}`. Sold-out card stays visible.

- [ ] **Step 1: Install component-testing tooling**

Run:
```bash
cd frontend && npm install -D @testing-library/react@^16 @testing-library/jest-dom@^6 jsdom@^25
```
This adds the deps to `package.json`. (React 19 is supported by @testing-library/react v16.)

- [ ] **Step 2: Write the failing component test**

`frontend/src/components/ProductCard.test.tsx`:

```tsx
// @vitest-environment jsdom
import '@testing-library/jest-dom'
import { render, screen } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { describe, expect, it } from 'vitest'
import { ProductCard } from './ProductCard'
import type { ProductSummary } from '../api/catalog'

const base: ProductSummary = {
  id: 1, name: 'Rose Quartz Bracelet', slug: 'rose-quartz-bracelet',
  imageUrl: 'rq.jpg', mrp: 1999, sellingPrice: 1499, discountPercent: 25,
  avgRating: 4.5, reviewCount: 12, sellingFast: true, soldOut: false,
}

function renderCard(overrides: Partial<ProductSummary> = {}) {
  render(
    <MemoryRouter>
      <ProductCard product={{ ...base, ...overrides }} />
    </MemoryRouter>,
  )
}

describe('ProductCard', () => {
  it('shows price, struck MRP and discount badge', () => {
    renderCard()
    expect(screen.getByText('₹1,499')).toBeInTheDocument()
    expect(screen.getByText('₹1,999')).toBeInTheDocument()
    expect(screen.getByText('25% OFF')).toBeInTheDocument()
    expect(screen.getByText('Selling Fast')).toBeInTheDocument()
  })

  it('links to the product page', () => {
    renderCard()
    expect(screen.getByRole('link')).toHaveAttribute('href', '/products/rose-quartz-bracelet')
  })

  it('hides discount badge when no discount', () => {
    renderCard({ discountPercent: 0, mrp: 1499 })
    expect(screen.queryByText(/OFF/)).not.toBeInTheDocument()
  })

  it('shows Sold Out and hides Selling Fast when out of stock', () => {
    renderCard({ soldOut: true })
    expect(screen.getByText('Sold Out')).toBeInTheDocument()
    expect(screen.queryByText('Selling Fast')).not.toBeInTheDocument()
  })
})
```

- [ ] **Step 3: Run it to verify it fails**

Run: `cd frontend && npm test -- ProductCard`
Expected: FAIL — `./ProductCard` and `./Rating` not found.

- [ ] **Step 4: Implement `Rating`**

`frontend/src/components/Rating.tsx`:

```tsx
export function Rating({ value, count }: { value: number; count: number }) {
  if (count === 0) return null
  return (
    <span className="rating" aria-label={`Rated ${value} out of 5 from ${count} reviews`}>
      ★ {value} <span className="rating-count">({count})</span>
    </span>
  )
}
```

- [ ] **Step 5: Implement `ProductCard` + styles**

`frontend/src/components/ProductCard.tsx`:

```tsx
import { Link } from 'react-router-dom'
import type { ProductSummary } from '../api/catalog'
import { formatInr, hasDiscount } from '../lib/format'
import { Rating } from './Rating'

export function ProductCard({ product }: { product: ProductSummary }) {
  return (
    <Link to={`/products/${product.slug}`} className="product-card">
      <div className="product-card-media">
        {product.imageUrl && <img src={product.imageUrl} alt={product.name} loading="lazy" />}
        {product.soldOut ? (
          <span className="badge badge-soldout">Sold Out</span>
        ) : (
          product.sellingFast && <span className="badge badge-fast">Selling Fast</span>
        )}
      </div>
      <div className="product-card-body">
        <h3 className="product-card-name">{product.name}</h3>
        <Rating value={product.avgRating} count={product.reviewCount} />
        <div className="product-card-price">
          <span className="price-selling">{formatInr(product.sellingPrice)}</span>
          {hasDiscount(product.discountPercent) && (
            <>
              <span className="price-mrp">{formatInr(product.mrp)}</span>
              <span className="price-off">{product.discountPercent}% OFF</span>
            </>
          )}
        </div>
      </div>
    </Link>
  )
}
```

`frontend/src/components/catalog.css`:

```css
.product-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(220px, 1fr));
  gap: 1.5rem;
}
.product-card {
  display: block;
  border: 1px solid #eee;
  border-radius: 12px;
  overflow: hidden;
  text-decoration: none;
  color: inherit;
  background: #fff;
}
.product-card-media { position: relative; aspect-ratio: 1; background: #f6f6f6; }
.product-card-media img { width: 100%; height: 100%; object-fit: cover; }
.badge {
  position: absolute; top: 8px; left: 8px;
  padding: 2px 8px; border-radius: 999px; font-size: 12px; font-weight: 600;
}
.badge-fast { background: #fff2cc; color: #8a6d00; }
.badge-soldout { background: #eee; color: #666; }
.product-card-body { padding: 0.75rem; }
.product-card-name { font-size: 0.95rem; margin: 0 0 0.25rem; }
.rating { font-size: 0.85rem; color: #b8860b; }
.rating-count { color: #888; }
.product-card-price { display: flex; align-items: baseline; gap: 0.5rem; margin-top: 0.5rem; }
.price-selling { font-weight: 700; }
.price-mrp { text-decoration: line-through; color: #999; font-size: 0.85rem; }
.price-off { color: #2e7d32; font-size: 0.8rem; font-weight: 600; }
.catalog-controls { display: flex; gap: 1rem; flex-wrap: wrap; align-items: center; margin: 1rem 0; }
.rail { margin: 2rem 0; }
.rail-header { display: flex; justify-content: space-between; align-items: baseline; }
.store-header {
  display: flex; justify-content: space-between; align-items: center;
  padding: 1rem 1.5rem; border-bottom: 1px solid #eee;
}
.store-header nav a { margin-right: 1rem; text-decoration: none; color: inherit; }
.pagination { display: flex; gap: 1rem; align-items: center; justify-content: center; margin: 2rem 0; }
```

- [ ] **Step 6: Run test to verify it passes**

Run: `cd frontend && npm test -- ProductCard`
Expected: PASS (4 tests).

- [ ] **Step 7: Commit**

```bash
git add frontend/package.json frontend/package-lock.json \
        frontend/src/components \
        frontend/src/components/ProductCard.test.tsx
git commit -m "feat(frontend): ProductCard and Rating components with tests

Co-Authored-By: Claude Opus 4.8 <noreply@anthropic.com>"
```

---

### Task 12: Listing / collection page (filter, sort, paginate)

**Files:**
- Create: `frontend/src/pages/ListingPage.tsx`
- Test: `frontend/src/pages/ListingPage.test.tsx`

**Interfaces:**
- Consumes: `listProducts`, `getCollection`, types (Task 10); `ProductCard` (Task 11); react-router `useParams`/`useSearchParams`.
- Produces: `<ListingPage />` — used for both `/shop` (all products) and `/collections/:slug` (collection-scoped). Renders a heading (collection name on collection routes), sort `<select>`, an in-stock checkbox, prev/next pagination, and a grid of `ProductCard`. Sort/page live in the URL query so the view is shareable/back-button friendly.

- [ ] **Step 1: Write the failing test**

`frontend/src/pages/ListingPage.test.tsx`:

```tsx
// @vitest-environment jsdom
import '@testing-library/jest-dom'
import { render, screen, waitFor } from '@testing-library/react'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { ListingPage } from './ListingPage'
import * as catalog from '../api/catalog'
import type { PageResponse, ProductSummary } from '../api/catalog'

const product: ProductSummary = {
  id: 1, name: 'Rose Quartz Bracelet', slug: 'rose-quartz-bracelet',
  imageUrl: 'rq.jpg', mrp: 1999, sellingPrice: 1499, discountPercent: 25,
  avgRating: 4.5, reviewCount: 12, sellingFast: true, soldOut: false,
}
const page: PageResponse<ProductSummary> = {
  content: [product], page: 0, size: 12, totalElements: 1, totalPages: 1,
}

afterEach(() => vi.restoreAllMocks())

describe('ListingPage', () => {
  it('renders products from listProducts on /shop', async () => {
    const spy = vi.spyOn(catalog, 'listProducts').mockResolvedValue(page)
    render(
      <MemoryRouter initialEntries={['/shop']}>
        <Routes>
          <Route path="/shop" element={<ListingPage />} />
        </Routes>
      </MemoryRouter>,
    )
    await waitFor(() => expect(screen.getByText('Rose Quartz Bracelet')).toBeInTheDocument())
    expect(spy).toHaveBeenCalled()
  })

  it('uses getCollection and shows the collection name on /collections/:slug', async () => {
    const spy = vi.spyOn(catalog, 'getCollection').mockResolvedValue({
      collection: { id: 3, name: 'Love', slug: 'love', collectionType: 'PURPOSE', sortOrder: 1 },
      products: page,
    })
    render(
      <MemoryRouter initialEntries={['/collections/love']}>
        <Routes>
          <Route path="/collections/:slug" element={<ListingPage />} />
        </Routes>
      </MemoryRouter>,
    )
    await waitFor(() => expect(screen.getByRole('heading', { name: 'Love' })).toBeInTheDocument())
    expect(spy).toHaveBeenCalledWith('love', expect.any(Object))
  })
})
```

- [ ] **Step 2: Run it to verify it fails**

Run: `cd frontend && npm test -- ListingPage`
Expected: FAIL — `./ListingPage` not found.

- [ ] **Step 3: Implement `ListingPage`**

`frontend/src/pages/ListingPage.tsx`:

```tsx
import { useEffect, useState } from 'react'
import { useParams, useSearchParams } from 'react-router-dom'
import {
  getCollection,
  listProducts,
  type PageResponse,
  type ProductListParams,
  type ProductSummary,
} from '../api/catalog'
import { ProductCard } from '../components/ProductCard'

const SORTS: { value: NonNullable<ProductListParams['sort']>; label: string }[] = [
  { value: 'newest', label: 'Newest' },
  { value: 'price_asc', label: 'Price: Low to High' },
  { value: 'price_desc', label: 'Price: High to Low' },
  { value: 'rating', label: 'Top Rated' },
]

export function ListingPage() {
  const { slug } = useParams()
  const [searchParams, setSearchParams] = useSearchParams()
  const [page, setPage] = useState<PageResponse<ProductSummary> | null>(null)
  const [title, setTitle] = useState(slug ? '' : 'Shop All')
  const [error, setError] = useState<string | null>(null)

  const sort = (searchParams.get('sort') ?? 'newest') as NonNullable<ProductListParams['sort']>
  const pageNo = Number(searchParams.get('page') ?? '0')
  const inStock = searchParams.get('inStock') === 'true'

  useEffect(() => {
    setError(null)
    const params: ProductListParams = { sort, page: pageNo, inStock: inStock || undefined }
    const load = slug
      ? getCollection(slug, params).then((res) => {
          setTitle(res.collection.name)
          return res.products
        })
      : listProducts(params)
    load.then(setPage).catch((e) => setError(e.message ?? 'Failed to load'))
  }, [slug, sort, pageNo, inStock])

  const update = (key: string, value: string | null) => {
    const next = new URLSearchParams(searchParams)
    if (value === null || value === '') next.delete(key)
    else next.set(key, value)
    if (key !== 'page') next.delete('page') // reset to first page on filter change
    setSearchParams(next)
  }

  return (
    <section className="listing">
      <h1>{title}</h1>
      {error && <p className="error">{error}</p>}
      <div className="catalog-controls">
        <label>
          Sort:{' '}
          <select value={sort} onChange={(e) => update('sort', e.target.value)}>
            {SORTS.map((s) => (
              <option key={s.value} value={s.value}>{s.label}</option>
            ))}
          </select>
        </label>
        <label>
          <input
            type="checkbox"
            checked={inStock}
            onChange={(e) => update('inStock', e.target.checked ? 'true' : null)}
          />{' '}
          In stock only
        </label>
      </div>

      {page && page.content.length === 0 && <p>No products found.</p>}
      <div className="product-grid">
        {page?.content.map((p) => <ProductCard key={p.id} product={p} />)}
      </div>

      {page && page.totalPages > 1 && (
        <div className="pagination">
          <button disabled={pageNo <= 0} onClick={() => update('page', String(pageNo - 1))}>
            Previous
          </button>
          <span>Page {pageNo + 1} of {page.totalPages}</span>
          <button
            disabled={pageNo + 1 >= page.totalPages}
            onClick={() => update('page', String(pageNo + 1))}
          >
            Next
          </button>
        </div>
      )}
    </section>
  )
}
```

- [ ] **Step 4: Run test to verify it passes**

Run: `cd frontend && npm test -- ListingPage`
Expected: PASS (2 tests).

- [ ] **Step 5: Commit**

```bash
git add frontend/src/pages/ListingPage.tsx frontend/src/pages/ListingPage.test.tsx
git commit -m "feat(frontend): product listing / collection page with sort, filter, pagination

Co-Authored-By: Claude Opus 4.8 <noreply@anthropic.com>"
```

---

### Task 13: Product detail page

**Files:**
- Create: `frontend/src/pages/ProductPage.tsx`
- Test: `frontend/src/pages/ProductPage.test.tsx`

**Interfaces:**
- Consumes: `getProduct`, `ProductDetail`, `VariantDto` (Task 10); `ProductCard` (Task 11); `formatInr`/`hasDiscount` (Task 10); react-router `useParams`.
- Produces: `<ProductPage />` — image gallery (primary + thumbnails), product name, `Rating`, certification label, a variant `<select>` that drives the displayed price/MRP/discount and disables **Add to Cart** when the selected variant is out of stock, description, and a "You may also like" grid of related `ProductCard`. (Add to Cart is a disabled/placeholder button in this phase — cart lands in Phase 3.) `404` → a "Product not found" message.

- [ ] **Step 1: Write the failing test**

`frontend/src/pages/ProductPage.test.tsx`:

```tsx
// @vitest-environment jsdom
import '@testing-library/jest-dom'
import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { ProductPage } from './ProductPage'
import * as catalog from '../api/catalog'
import type { ProductDetail } from '../api/catalog'

const detail: ProductDetail = {
  id: 1, name: 'Amethyst Cluster', slug: 'amethyst-cluster',
  description: 'Raw amethyst.', certificationLabel: 'Lab Certified',
  avgRating: 4.2, reviewCount: 8, sellingFast: false, soldOut: false,
  images: [{ url: 'a.jpg', sortOrder: 0 }, { url: 'b.jpg', sortOrder: 1 }],
  variants: [
    { id: 10, label: 'Small', mrp: 1000, sellingPrice: 800, discountPercent: 20, stockQty: 4, sku: 'AM-S', soldOut: false },
    { id: 11, label: 'Large', mrp: 2000, sellingPrice: 1800, discountPercent: 10, stockQty: 0, sku: 'AM-L', soldOut: true },
  ],
  collections: [], related: [],
}

function renderAt(slug: string) {
  render(
    <MemoryRouter initialEntries={[`/products/${slug}`]}>
      <Routes>
        <Route path="/products/:slug" element={<ProductPage />} />
      </Routes>
    </MemoryRouter>,
  )
}

afterEach(() => vi.restoreAllMocks())

describe('ProductPage', () => {
  it('shows the first variant price and switches on selection', async () => {
    vi.spyOn(catalog, 'getProduct').mockResolvedValue(detail)
    renderAt('amethyst-cluster')
    await waitFor(() => expect(screen.getByText('Amethyst Cluster')).toBeInTheDocument())
    expect(screen.getByText('₹800')).toBeInTheDocument()

    await userEvent.selectOptions(screen.getByLabelText(/variant/i), 'AM-L')
    expect(screen.getByText('₹1,800')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: /add to cart/i })).toBeDisabled()
  })

  it('renders not-found on 404', async () => {
    vi.spyOn(catalog, 'getProduct').mockRejectedValue(
      Object.assign(new Error('nope'), { status: 404 }),
    )
    renderAt('ghost')
    await waitFor(() => expect(screen.getByText(/not found/i)).toBeInTheDocument())
  })
})
```

> `@testing-library/user-event` ships as part of the `@testing-library` install in Task 11's step; if it is not present, add it: `npm install -D @testing-library/user-event@^14`.

- [ ] **Step 2: Run it to verify it fails**

Run: `cd frontend && npm test -- ProductPage`
Expected: FAIL — `./ProductPage` not found.

- [ ] **Step 3: Implement `ProductPage`**

`frontend/src/pages/ProductPage.tsx`:

```tsx
import { useEffect, useState } from 'react'
import { useParams } from 'react-router-dom'
import { getProduct, type ProductDetail, type VariantDto } from '../api/catalog'
import { ProductCard } from '../components/ProductCard'
import { Rating } from '../components/Rating'
import { formatInr, hasDiscount } from '../lib/format'

export function ProductPage() {
  const { slug } = useParams()
  const [product, setProduct] = useState<ProductDetail | null>(null)
  const [selectedSku, setSelectedSku] = useState<string | null>(null)
  const [notFound, setNotFound] = useState(false)

  useEffect(() => {
    if (!slug) return
    setNotFound(false)
    getProduct(slug)
      .then((p) => {
        setProduct(p)
        setSelectedSku(p.variants[0]?.sku ?? null)
      })
      .catch((e: { status?: number }) => {
        if (e.status === 404) setNotFound(true)
      })
  }, [slug])

  if (notFound) return <p className="error">Product not found.</p>
  if (!product) return <p>Loading…</p>

  const variant: VariantDto | undefined =
    product.variants.find((v) => v.sku === selectedSku) ?? product.variants[0]
  const mainImage = product.images[0]?.url

  return (
    <article className="product-detail">
      <div className="product-gallery">
        {mainImage && <img className="product-hero" src={mainImage} alt={product.name} />}
        <div className="product-thumbs">
          {product.images.map((img) => (
            <img key={img.url} src={img.url} alt={product.name} width={64} height={64} />
          ))}
        </div>
      </div>

      <div className="product-info">
        <h1>{product.name}</h1>
        <Rating value={product.avgRating} count={product.reviewCount} />
        {product.certificationLabel && (
          <p className="cert-badge">✓ {product.certificationLabel}</p>
        )}

        {variant && (
          <div className="product-price">
            <span className="price-selling">{formatInr(variant.sellingPrice)}</span>
            {hasDiscount(variant.discountPercent) && (
              <>
                <span className="price-mrp">{formatInr(variant.mrp)}</span>
                <span className="price-off">{variant.discountPercent}% OFF</span>
              </>
            )}
          </div>
        )}

        {product.variants.length > 0 && (
          <label>
            Variant:{' '}
            <select
              value={selectedSku ?? ''}
              onChange={(e) => setSelectedSku(e.target.value)}
            >
              {product.variants.map((v) => (
                <option key={v.sku} value={v.sku}>
                  {v.label}{v.soldOut ? ' — Sold Out' : ''}
                </option>
              ))}
            </select>
          </label>
        )}

        <button className="add-to-cart" disabled={!variant || variant.soldOut}>
          {variant && variant.soldOut ? 'Sold Out' : 'Add to Cart'}
        </button>

        {product.description && <p className="product-description">{product.description}</p>}
      </div>

      {product.related.length > 0 && (
        <section className="rail">
          <h2>You may also like</h2>
          <div className="product-grid">
            {product.related.map((p) => <ProductCard key={p.id} product={p} />)}
          </div>
        </section>
      )}
    </article>
  )
}
```

- [ ] **Step 4: Run test to verify it passes**

Run: `cd frontend && npm test -- ProductPage`
Expected: PASS (2 tests).

- [ ] **Step 5: Commit**

```bash
git add frontend/src/pages/ProductPage.tsx frontend/src/pages/ProductPage.test.tsx
git commit -m "feat(frontend): product detail page with gallery and variant selector

Co-Authored-By: Claude Opus 4.8 <noreply@anthropic.com>"
```

---

### Task 14: Home rails, store header, route wiring + phase smoke

**Files:**
- Create: `frontend/src/components/StoreHeader.tsx`
- Rewrite: `frontend/src/pages/HomePage.tsx`
- Modify: `frontend/src/App.tsx` (public storefront routes)
- Modify: `frontend/src/main.tsx` (import `catalog.css` once — if not already imported by components)
- Test: `frontend/src/pages/HomePage.test.tsx`

**Interfaces:**
- Consumes: `listCollections`, `listProducts`, `CollectionDto` (Task 10); `ProductCard` (Task 11); `useAuth` (Phase 1); react-router.
- Produces:
  - `<StoreHeader />` — brand link to `/`, nav to `/shop`, and auth-aware right side (user name + Sign out when logged in, else Login/Register links).
  - `<HomePage />` — hero, Shop-by-Stone / Shop-by-Purpose / Shop-by-Zodiac rails (one row per `collectionType`, each a few cards fetched via `listProducts({ collection: slug, size: 4 })`), and a Best Sellers rail (`listProducts({ sort: 'rating', size: 4 })`).
  - `App.tsx` routes: `/` (Home), `/shop` (Listing), `/collections/:slug` (Listing), `/products/:slug` (Product) all **public**; `/login`, `/register` public. Cart/account remain for Phase 3.

- [ ] **Step 1: Write the failing test**

`frontend/src/pages/HomePage.test.tsx`:

```tsx
// @vitest-environment jsdom
import '@testing-library/jest-dom'
import { render, screen, waitFor } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { HomePage } from './HomePage'
import * as catalog from '../api/catalog'
import type { CollectionDto, PageResponse, ProductSummary } from '../api/catalog'
import { AuthProvider } from '../auth/AuthContext'

const collections: CollectionDto[] = [
  { id: 1, name: 'Rose Quartz', slug: 'rose-quartz', collectionType: 'STONE', sortOrder: 1 },
  { id: 2, name: 'Love', slug: 'love', collectionType: 'PURPOSE', sortOrder: 1 },
]
const product: ProductSummary = {
  id: 1, name: 'Rose Quartz Bracelet', slug: 'rose-quartz-bracelet',
  imageUrl: 'rq.jpg', mrp: 1999, sellingPrice: 1499, discountPercent: 25,
  avgRating: 4.5, reviewCount: 12, sellingFast: true, soldOut: false,
}
const page: PageResponse<ProductSummary> = {
  content: [product], page: 0, size: 4, totalElements: 1, totalPages: 1,
}

afterEach(() => {
  vi.restoreAllMocks()
  localStorage.clear()
})

describe('HomePage', () => {
  it('renders a rail per collection type with product cards', async () => {
    vi.spyOn(catalog, 'listCollections').mockResolvedValue(collections)
    vi.spyOn(catalog, 'listProducts').mockResolvedValue(page)
    render(
      <AuthProvider>
        <MemoryRouter>
          <HomePage />
        </MemoryRouter>
      </AuthProvider>,
    )
    await waitFor(() => expect(screen.getByText(/Shop by Stone/i)).toBeInTheDocument())
    expect(screen.getByText(/Shop by Purpose/i)).toBeInTheDocument()
    expect(screen.getAllByText('Rose Quartz Bracelet').length).toBeGreaterThan(0)
  })
})
```

- [ ] **Step 2: Run it to verify it fails**

Run: `cd frontend && npm test -- HomePage`
Expected: FAIL — new `HomePage` export/shape not present.

- [ ] **Step 3: Implement `StoreHeader`**

`frontend/src/components/StoreHeader.tsx`:

```tsx
import { Link } from 'react-router-dom'
import { useAuth } from '../auth/AuthContext'

export function StoreHeader() {
  const { user, logout } = useAuth()
  return (
    <header className="store-header">
      <Link to="/" className="brand"><strong>Avna Gems</strong></Link>
      <nav>
        <Link to="/shop">Shop</Link>
        {user ? (
          <>
            <span>Hi, {user.name}</span>{' '}
            <button onClick={logout}>Sign out</button>
          </>
        ) : (
          <>
            <Link to="/login">Login</Link>
            <Link to="/register">Register</Link>
          </>
        )}
      </nav>
    </header>
  )
}
```

- [ ] **Step 4: Rewrite `HomePage`**

`frontend/src/pages/HomePage.tsx`:

```tsx
import { useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import {
  listCollections,
  listProducts,
  type CollectionDto,
  type CollectionType,
  type ProductSummary,
} from '../api/catalog'
import { ProductCard } from '../components/ProductCard'

const RAIL_ORDER: { type: CollectionType; heading: string }[] = [
  { type: 'STONE', heading: 'Shop by Stone' },
  { type: 'PURPOSE', heading: 'Shop by Purpose' },
  { type: 'ZODIAC', heading: 'Shop by Zodiac' },
]
const RAIL_SIZE = 4

interface Rail {
  heading: string
  slug: string
  collectionName: string
  products: ProductSummary[]
}

export function HomePage() {
  const [rails, setRails] = useState<Rail[]>([])
  const [bestSellers, setBestSellers] = useState<ProductSummary[]>([])

  useEffect(() => {
    listCollections().then(async (collections: CollectionDto[]) => {
      const built: Rail[] = []
      for (const { type, heading } of RAIL_ORDER) {
        const first = collections
          .filter((c) => c.collectionType === type)
          .sort((a, b) => a.sortOrder - b.sortOrder)[0]
        if (!first) continue
        const page = await listProducts({ collection: first.slug, size: RAIL_SIZE })
        built.push({ heading, slug: first.slug, collectionName: first.name, products: page.content })
      }
      setRails(built)
    })
    listProducts({ sort: 'rating', size: RAIL_SIZE }).then((p) => setBestSellers(p.content))
  }, [])

  return (
    <div className="home">
      <section className="hero">
        <h1>Natural, Lab-Certified Crystals</h1>
        <p>Hand-picked for love, calm, and everyday energy.</p>
        <Link to="/shop" className="hero-cta">Shop All</Link>
      </section>

      {rails.map((rail) => (
        <section key={rail.heading} className="rail">
          <div className="rail-header">
            <h2>{rail.heading}</h2>
            <Link to={`/collections/${rail.slug}`}>View {rail.collectionName} →</Link>
          </div>
          <div className="product-grid">
            {rail.products.map((p) => <ProductCard key={p.id} product={p} />)}
          </div>
        </section>
      ))}

      {bestSellers.length > 0 && (
        <section className="rail">
          <h2>Best Sellers</h2>
          <div className="product-grid">
            {bestSellers.map((p) => <ProductCard key={p.id} product={p} />)}
          </div>
        </section>
      )}
    </div>
  )
}
```

- [ ] **Step 5: Wire routes in `App.tsx`**

Replace `frontend/src/App.tsx` with:

```tsx
import { BrowserRouter, Route, Routes } from 'react-router-dom'
import { AuthProvider } from './auth/AuthContext'
import { StoreHeader } from './components/StoreHeader'
import { HomePage } from './pages/HomePage'
import { ListingPage } from './pages/ListingPage'
import { ProductPage } from './pages/ProductPage'
import { LoginPage } from './pages/LoginPage'
import { RegisterPage } from './pages/RegisterPage'
import './components/catalog.css'

export default function App() {
  return (
    <AuthProvider>
      <BrowserRouter>
        <StoreHeader />
        <main className="store-main">
          <Routes>
            <Route path="/" element={<HomePage />} />
            <Route path="/shop" element={<ListingPage />} />
            <Route path="/collections/:slug" element={<ListingPage />} />
            <Route path="/products/:slug" element={<ProductPage />} />
            <Route path="/login" element={<LoginPage />} />
            <Route path="/register" element={<RegisterPage />} />
          </Routes>
        </main>
      </BrowserRouter>
    </AuthProvider>
  )
}
```

> The Phase 1 `HomePage` was a protected "welcome" screen; it is intentionally replaced by the public storefront home. `ProtectedRoute` stays in the tree for Phase 3 (cart/checkout/account). Verify `LoginPage`/`RegisterPage` still import cleanly; their redirect-on-success target may point at `/` — that is fine (now the storefront home).

- [ ] **Step 6: Run the frontend suite + typecheck + build**

Run:
```bash
cd frontend && npm test && npm run build
```
Expected: all vitest files pass; `tsc -b && vite build` completes with no type errors. Fix any type mismatches surfaced by the build before continuing.

- [ ] **Step 7: Commit**

```bash
git add frontend/src/App.tsx frontend/src/components/StoreHeader.tsx \
        frontend/src/pages/HomePage.tsx frontend/src/pages/HomePage.test.tsx
git commit -m "feat(frontend): storefront home rails, header, public routes

Co-Authored-By: Claude Opus 4.8 <noreply@anthropic.com>"
```

- [ ] **Step 8: Full-stack smoke (manual, with dev seed)**

Run the backend under the `dev` profile so the seeder populates the catalog, then the frontend, and confirm the browse flow end-to-end:

```bash
# terminal 1 — backend (Colima running, Postgres up via docker-compose from Phase 1)
cd backend && JAVA_HOME=/opt/homebrew/opt/openjdk@17 AVNA_JWT_SECRET=<dev-secret> \
  SPRING_PROFILES_ACTIVE=dev ./mvnw spring-boot:run

# terminal 2 — frontend
cd frontend && npm run dev
```

Verify (browser at the Vite dev URL):
1. Home shows Shop-by-Stone / Purpose / Zodiac rails + Best Sellers with seeded products.
2. Clicking a rail heading opens the collection page; sort + in-stock filter + pagination work.
3. Clicking a card opens the product page; the variant selector switches price; "Taurus Zodiac Kit" (seeded stock 0) shows **Sold Out** and a disabled button.
4. `GET /api/products` and `GET /api/products/{slug}` succeed without a token (public).

Also confirm with curl (no auth):
```bash
curl -s localhost:8080/api/products | head -c 300
curl -s localhost:8080/api/collections | head -c 300
curl -s localhost:8080/api/products/rose-quartz-bracelet | head -c 300
```

- [ ] **Step 9: Update the progress ledger**

Append Phase 2 status to `.superpowers/sdd/progress.md` (or start a Phase 2 section) recording task completions and any deferred findings. No commit of the ledger is required unless the repo tracks it.

---

## Self-Review

**1. Spec coverage** (design §3–§6, §12 catalog rows):
- Products / variants / images / typed collections / product_collections m2m → Tasks 1–2. ✅
- MRP + selling price, computed % OFF badge → `PricingUtil` + mapper (Tasks 2–3), card + product page (Tasks 11, 13). ✅
- Search/filter/sort/pagination → Task 4 (`/api/products`). ✅ (Text search by name is **not** in this phase — see note below.)
- Product page: gallery, variant selector, certification badge, description, related products → Tasks 5, 13. ✅
- Collection pages with filter/sort/pagination + "Viewing 1–N" → Tasks 6, 12 (pagination shows "Page X of Y" rather than the exact "Viewing 1–48 of N" wording — acceptable variant; refine in polish). ✅
- Home rails (stone/purpose/zodiac), best sellers, product cards, Sold Out / Selling Fast / certification badges → Tasks 11, 14. ✅
- Combos as plain products → no bundle schema; nothing extra needed. ✅
- Admin product/variant/collection CRUD (create/update) → Tasks 7–8 (backend only; admin **UI** stays Phase 6 per the chosen scope). ✅
- Reviews (`avg_rating`/`review_count`) → columns exist and default 0; population is Phase 5. ✅ (correctly deferred)

**2. Placeholder scan:** no TBD/TODO/"add error handling"/"similar to Task N" — every code step contains full code. ✅

**3. Type consistency:** `ProductQuery`, `ProductWriteRequest`/`VariantWrite`/`ImageWrite`, `ProductSummary`/`ProductDetail`/`VariantDto`/`ImageDto`/`CollectionDto`/`CollectionDetailResponse`, `PageResponse.of`, `recomputeDenormalized()`, `existsByVariantsSku`, `findRelated`, `findByActiveTrueOrderBySortOrderAscNameAsc` are defined once (Tasks 2–8) and referenced with matching names/signatures downstream. Frontend types mirror the backend DTOs field-for-field (Task 10) and are the ones consumed in Tasks 11–14. ✅

**Known scope boundaries (intentional, not gaps):**
- **No free-text product search** (`?q=`) in this phase — the spec lists "search" under catalog, but v1's storefront navigates by collection/filter/sort. If you want a search box now, it's a small add (ILIKE on `name`); flag it and I'll insert a task. Otherwise it moves to a later phase.
- **N+1 on listing** (variants/images lazy-loaded per product during mapping) — acceptable at v1 catalog size; `@EntityGraph`/`@BatchSize` optimization deferred to Phase 6, noted in Task 4.
- **GST** is out of this phase (spec §8 — order-time concern, Phase 3). Confirm rates with your CA before Phase 3.
- **Image upload** is out of scope — admin write takes image **URLs** (object storage upload is a Phase 6 admin concern). v1 seed uses placeholder URLs.

---

## Execution Handoff

**Plan complete and saved to `docs/plans/2026-07-16-phase-2-catalog.md`. Two execution options:**

**1. Subagent-Driven (recommended)** — I dispatch a fresh subagent per task, review between tasks (spec + quality), fast iteration. This is what built Phase 1.

**2. Inline Execution** — Execute tasks in this session using executing-plans, batch execution with checkpoints for review.

**Which approach?**
