# Phase 3 — Cart, Orders & COD Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Add a server-authoritative cart, address book, a config-driven pricing/GST engine, and Cash-on-Delivery order placement with order history — everything a logged-in customer needs to check out via COD.

**Architecture:** Build on the Phase 1 (auth) + Phase 2 (catalog) codebase. New backend modules `cart`, `order`, and `account` (addresses) alongside the existing `catalog`. All prices are recomputed server-side from catalog data at cart-read and order-placement time — client-supplied prices are never trusted. Every dynamic money value (GST rates per tax category, COD fee, COD cap, prepaid-discount %) lives in `application.yml` under `avna.pricing`, bound to a typed `PricingProperties` bean, so rates change by editing config + restart (no schema or code change; per-environment via `qa.yml`/`production.yml` later). Prices are **GST-inclusive** (retail norm); the GST component is backed out per line using the product's tax category. Online (Razorpay) checkout is **out of scope — Phase 4**; the pricing engine computes the online/prepaid breakdown for *display* only, but only the COD path can place an order.

**Tech Stack:** Spring Boot 3.4.1 (Java 17), PostgreSQL 16 + Flyway, JPA/Hibernate, Spring Security (existing JWT filter), Testcontainers (`*IT`), JUnit 5 + AssertJ. Frontend: React 19 + Vite + TypeScript + react-router-dom 7, vitest 4 + @testing-library/react.

## Global Constraints

- Base package `com.avnagems.api`; new sub-packages `com.avnagems.api.cart`, `com.avnagems.api.order`, `com.avnagems.api.account`.
- All new endpoints under `/api/`. Cart/address/order endpoints require an authenticated user (covered by existing `anyRequest().authenticated()` in `SecurityConfig` — do **not** add them to `permitAll`).
- The authenticated user id is `Long.valueOf(principal.getName())` (the JWT filter sets the principal name to the user id). Controllers take `java.security.Principal principal`.
- PostgreSQL only. Integration tests extend `com.avnagems.api.AbstractIntegrationTest` (Testcontainers `postgres:16-alpine`). No H2.
- Flyway migrations are additive and forward-only. Next version is **V3** (V1 users, V2 catalog already exist).
- Error responses use the existing `{code,message}` contract via `ApiException` (thrown) + `GlobalExceptionHandler`. Never invent a second error shape.
- Money is `BigDecimal` mapped to `NUMERIC(10,2)`; all money math rounds HALF_UP to 2 decimals. Percentages are `BigDecimal` (e.g. `3`, `18`, `5`).
- Prices are **GST-inclusive**. GST is a *component of* the price shown, never added on top.
- `open-in-view: false` is set. Any read path that touches lazy associations must be inside a `@Transactional(readOnly = true)` service method.
- Commit trailer on every commit: `Co-Authored-By: Claude Opus 4.8 <noreply@anthropic.com>`.
- **Out of scope (YAGNI):** coupons/promo codes, Razorpay/online payment capture, invoice PDF, email/SMS, admin order management UI. These are later phases. Do not add tables, columns, or code for them.

---

## File Structure

**Backend — created:**
- `backend/src/main/resources/db/migration/V3__create_cart_orders.sql` — addresses, carts, cart_items, orders, order_items; adds `products.tax_category`.
- `backend/src/main/java/com/avnagems/api/common/PricingProperties.java` — `@ConfigurationProperties("avna.pricing")` typed config (GST rates map, COD fee/cap, prepaid %).
- `backend/src/main/java/com/avnagems/api/account/Address.java`, `AddressRepository.java`, `AddressService.java`, `AddressController.java`, `dto/AddressDto.java`, `dto/AddressWriteRequest.java`.
- `backend/src/main/java/com/avnagems/api/cart/Cart.java`, `CartItem.java`, `CartRepository.java`, `CartService.java`, `CartController.java`, `dto/CartDto.java`, `dto/CartItemDto.java`, `dto/AddItemRequest.java`, `dto/UpdateItemRequest.java`.
- `backend/src/main/java/com/avnagems/api/order/Order.java`, `OrderItem.java`, `OrderStatus.java`, `PaymentMode.java`, `OrderRepository.java`, `OrderPricingService.java`, `PriceBreakdown.java`, `OrderService.java`, `OrderController.java`, `dto/PlaceOrderRequest.java`, `dto/OrderDto.java`, `dto/OrderItemDto.java`, `dto/OrderSummaryDto.java`, `dto/CheckoutQuoteDto.java`.

**Backend — modified:**
- `backend/src/main/java/com/avnagems/api/common/PricingUtil.java` — add `inclusiveGstComponent(...)`.
- `backend/src/main/java/com/avnagems/api/catalog/Product.java` — add `taxCategory` field.
- `backend/src/main/java/com/avnagems/api/catalog/dto/ProductWriteRequest.java` + `admin/AdminCatalogService.java` — accept/persist `taxCategory`.
- `backend/src/main/resources/application.yml` — `avna.pricing` block.

**Frontend — created:**
- `frontend/src/api/cart.ts`, `frontend/src/api/orders.ts` — API clients + types.
- `frontend/src/cart/CartContext.tsx` — cart state provider + `useCart`.
- `frontend/src/pages/CartPage.tsx`, `CheckoutPage.tsx`, `OrderConfirmationPage.tsx`, `OrdersPage.tsx`, `OrderDetailPage.tsx`.
- `frontend/src/components/AddressForm.tsx`.

**Frontend — modified:**
- `frontend/src/App.tsx` — new routes (protected via existing `ProtectedRoute`).
- `frontend/src/components/StoreHeader.tsx` — cart badge + count.
- `frontend/src/components/ProductCard.tsx`, `frontend/src/pages/ProductPage.tsx` — wire Add-to-Cart / Buy-Now.

---

## Task 1: V3 migration + `tax_category` on products

**Files:**
- Create: `backend/src/main/resources/db/migration/V3__create_cart_orders.sql`
- Create: `backend/src/test/java/com/avnagems/api/order/OrderSchemaIT.java`
- Modify: `backend/src/main/java/com/avnagems/api/catalog/Product.java`

**Interfaces:**
- Produces: tables `addresses`, `carts`, `cart_items`, `orders`, `order_items`; column `products.tax_category VARCHAR NOT NULL DEFAULT 'GEMSTONE_JEWELLERY'`. `Product.getTaxCategory()/setTaxCategory(String)`.

- [ ] **Step 1: Write the migration**

Create `V3__create_cart_orders.sql`:

```sql
ALTER TABLE products
    ADD COLUMN tax_category VARCHAR(64) NOT NULL DEFAULT 'GEMSTONE_JEWELLERY';

CREATE TABLE addresses (
    id          BIGGENERATED_PLACEHOLDER,
    user_id     BIGINT NOT NULL REFERENCES users(id),
    name        VARCHAR(120) NOT NULL,
    line1       VARCHAR(200) NOT NULL,
    line2       VARCHAR(200),
    city        VARCHAR(100) NOT NULL,
    state       VARCHAR(100) NOT NULL,
    pincode     VARCHAR(10)  NOT NULL,
    phone       VARCHAR(20)  NOT NULL,
    is_default  BOOLEAN NOT NULL DEFAULT FALSE,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_addresses_user ON addresses(user_id);

CREATE TABLE carts (
    id         BIGGENERATED_PLACEHOLDER,
    user_id    BIGINT NOT NULL UNIQUE REFERENCES users(id),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE cart_items (
    id         BIGGENERATED_PLACEHOLDER,
    cart_id    BIGINT NOT NULL REFERENCES carts(id) ON DELETE CASCADE,
    variant_id BIGINT NOT NULL REFERENCES product_variants(id),
    qty        INT NOT NULL CHECK (qty > 0),
    CONSTRAINT uq_cart_variant UNIQUE (cart_id, variant_id)
);
CREATE INDEX idx_cart_items_cart ON cart_items(cart_id);

CREATE TABLE orders (
    id                BIGGENERATED_PLACEHOLDER,
    user_id           BIGINT NOT NULL REFERENCES users(id),
    status            VARCHAR(32) NOT NULL,
    payment_mode      VARCHAR(16) NOT NULL,
    subtotal          NUMERIC(10,2) NOT NULL,
    gst_amount        NUMERIC(10,2) NOT NULL,
    cod_fee           NUMERIC(10,2) NOT NULL DEFAULT 0,
    prepaid_discount  NUMERIC(10,2) NOT NULL DEFAULT 0,
    total             NUMERIC(10,2) NOT NULL,
    ship_name         VARCHAR(120) NOT NULL,
    ship_line1        VARCHAR(200) NOT NULL,
    ship_line2        VARCHAR(200),
    ship_city         VARCHAR(100) NOT NULL,
    ship_state        VARCHAR(100) NOT NULL,
    ship_pincode      VARCHAR(10)  NOT NULL,
    ship_phone        VARCHAR(20)  NOT NULL,
    created_at        TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT chk_orders_total_nonneg CHECK (total >= 0)
);
CREATE INDEX idx_orders_user ON orders(user_id);

CREATE TABLE order_items (
    id                BIGGENERATED_PLACEHOLDER,
    order_id          BIGINT NOT NULL REFERENCES orders(id) ON DELETE CASCADE,
    variant_id        BIGINT NOT NULL REFERENCES product_variants(id),
    product_name      VARCHAR(200) NOT NULL,
    variant_label     VARCHAR(120) NOT NULL,
    sku               VARCHAR(64)  NOT NULL,
    qty               INT NOT NULL CHECK (qty > 0),
    unit_mrp          NUMERIC(10,2) NOT NULL,
    unit_selling_price NUMERIC(10,2) NOT NULL,
    gst_rate_percent  NUMERIC(5,2) NOT NULL,
    line_total        NUMERIC(10,2) NOT NULL
);
CREATE INDEX idx_order_items_order ON order_items(order_id);
```

Replace every `BIGGENERATED_PLACEHOLDER` with `BIGINT GENERATED BY DEFAULT AS IDENTITY PRIMARY KEY` (match the exact identity syntax used in `V2__create_catalog.sql` — open it and copy the primary-key column definition verbatim so V3 is consistent).

- [ ] **Step 2: Add the field to `Product.java`**

Add to `Product` (near the other simple columns), with getter/setter matching the file's style:

```java
    @Column(name = "tax_category", nullable = false)
    private String taxCategory = "GEMSTONE_JEWELLERY";

    public String getTaxCategory() { return taxCategory; }
    public void setTaxCategory(String taxCategory) { this.taxCategory = taxCategory; }
```

- [ ] **Step 3: Write the schema integration test**

Create `OrderSchemaIT.java` (mirror `catalog/CatalogSchemaIT.java` — open it for the exact pattern of asserting tables/columns exist via `JdbcTemplate` or metadata):

```java
package com.avnagems.api.order;

import com.avnagems.api.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.assertj.core.api.Assertions.assertThat;

class OrderSchemaIT extends AbstractIntegrationTest {

    @Autowired JdbcTemplate jdbc;

    @Test
    void orderTablesExist() {
        for (String table : new String[]{"addresses", "carts", "cart_items", "orders", "order_items"}) {
            Integer count = jdbc.queryForObject(
                "SELECT count(*) FROM information_schema.tables WHERE table_name = ?",
                Integer.class, table);
            assertThat(count).as(table).isEqualTo(1);
        }
    }

    @Test
    void productsHaveTaxCategory() {
        Integer count = jdbc.queryForObject(
            "SELECT count(*) FROM information_schema.columns "
                + "WHERE table_name = 'products' AND column_name = 'tax_category'",
            Integer.class);
        assertThat(count).isEqualTo(1);
    }
}
```

- [ ] **Step 4: Run the test to verify it passes**

Run: `cd backend && JAVA_HOME=/opt/homebrew/opt/openjdk@17 TESTCONTAINERS_DOCKER_SOCKET_OVERRIDE=/var/run/docker.sock ./mvnw test -Dtest=OrderSchemaIT`
Expected: PASS (2 tests). Flyway applies V3 on the Testcontainers Postgres and `ddl-auto: validate` confirms the `Product` mapping matches.

- [ ] **Step 5: Commit**

```bash
git add backend/src/main/resources/db/migration/V3__create_cart_orders.sql \
        backend/src/main/java/com/avnagems/api/catalog/Product.java \
        backend/src/test/java/com/avnagems/api/order/OrderSchemaIT.java
git commit -m "feat(order): V3 schema for cart, addresses, orders + product tax_category

Co-Authored-By: Claude Opus 4.8 <noreply@anthropic.com>"
```

---

## Task 2: `PricingProperties` config + GST backout util

**Files:**
- Create: `backend/src/main/java/com/avnagems/api/common/PricingProperties.java`
- Modify: `backend/src/main/java/com/avnagems/api/common/PricingUtil.java`
- Modify: `backend/src/main/resources/application.yml`
- Test: `backend/src/test/java/com/avnagems/api/common/PricingUtilTest.java` (create)
- Test: `backend/src/test/java/com/avnagems/api/common/PricingPropertiesIT.java` (create)

**Interfaces:**
- Produces:
  - `PricingUtil.inclusiveGstComponent(BigDecimal grossInclusive, BigDecimal ratePercent) -> BigDecimal` (2dp HALF_UP; `0.00` when gross null/≤0 or rate null/≤0).
  - `PricingProperties` bean with:
    - `getGst().rateFor(String category) -> BigDecimal` (returns the category's rate, else `defaultRatePercent`)
    - `getCod().getFee() -> BigDecimal`, `getCod().getMaxOrderTotal() -> BigDecimal`
    - `getPrepaidDiscountPercent() -> BigDecimal`

- [ ] **Step 1: Write the failing unit test for GST backout**

Create `PricingUtilTest.java`:

```java
package com.avnagems.api.common;

import org.junit.jupiter.api.Test;
import java.math.BigDecimal;
import static org.assertj.core.api.Assertions.assertThat;

class PricingUtilTest {

    @Test
    void backsOutThreePercentGstFromInclusivePrice() {
        // 1030 inclusive @3% -> base 1000, gst 30.00
        BigDecimal gst = PricingUtil.inclusiveGstComponent(new BigDecimal("1030.00"), new BigDecimal("3"));
        assertThat(gst).isEqualByComparingTo("30.00");
    }

    @Test
    void backsOutEighteenPercentGst() {
        // 1180 inclusive @18% -> base 1000, gst 180.00
        BigDecimal gst = PricingUtil.inclusiveGstComponent(new BigDecimal("1180.00"), new BigDecimal("18"));
        assertThat(gst).isEqualByComparingTo("180.00");
    }

    @Test
    void roundsHalfUpToTwoDecimals() {
        BigDecimal gst = PricingUtil.inclusiveGstComponent(new BigDecimal("999.00"), new BigDecimal("3"));
        assertThat(gst).isEqualByComparingTo("29.10"); // 999 - 999/1.03 = 29.097... -> 29.10
    }

    @Test
    void returnsZeroForNonPositiveOrNullInputs() {
        assertThat(PricingUtil.inclusiveGstComponent(null, new BigDecimal("3"))).isEqualByComparingTo("0.00");
        assertThat(PricingUtil.inclusiveGstComponent(new BigDecimal("100"), null)).isEqualByComparingTo("0.00");
        assertThat(PricingUtil.inclusiveGstComponent(new BigDecimal("0"), new BigDecimal("3"))).isEqualByComparingTo("0.00");
        assertThat(PricingUtil.inclusiveGstComponent(new BigDecimal("100"), new BigDecimal("0"))).isEqualByComparingTo("0.00");
    }
}
```

- [ ] **Step 2: Run to verify it fails**

Run: `cd backend && JAVA_HOME=/opt/homebrew/opt/openjdk@17 ./mvnw test -Dtest=PricingUtilTest`
Expected: FAIL / compile error — `inclusiveGstComponent` does not exist. (This is a plain unit test; no Docker needed.)

- [ ] **Step 3: Implement the util method**

Add to `PricingUtil` (keep the existing `discountPercent` untouched):

```java
    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    /**
     * GST component contained within a GST-inclusive gross amount, for the given
     * whole-or-fractional rate percent. gst = gross - gross / (1 + rate/100).
     * Rounded HALF_UP to 2 decimals. Returns 0.00 when gross null/&le;0 or rate null/&le;0.
     */
    public static BigDecimal inclusiveGstComponent(BigDecimal grossInclusive, BigDecimal ratePercent) {
        if (grossInclusive == null || ratePercent == null
                || grossInclusive.compareTo(BigDecimal.ZERO) <= 0
                || ratePercent.compareTo(BigDecimal.ZERO) <= 0) {
            return new BigDecimal("0.00");
        }
        BigDecimal divisor = BigDecimal.ONE.add(ratePercent.divide(HUNDRED, 10, RoundingMode.HALF_UP));
        BigDecimal base = grossInclusive.divide(divisor, 2, RoundingMode.HALF_UP);
        return grossInclusive.subtract(base).setScale(2, RoundingMode.HALF_UP);
    }
```

- [ ] **Step 4: Run to verify it passes**

Run: `cd backend && JAVA_HOME=/opt/homebrew/opt/openjdk@17 ./mvnw test -Dtest=PricingUtilTest`
Expected: PASS (4 tests).

- [ ] **Step 5: Create `PricingProperties`**

Create `PricingProperties.java`:

```java
package com.avnagems.api.common;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Map;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Component
@ConfigurationProperties(prefix = "avna.pricing")
public class PricingProperties {

    private Gst gst = new Gst();
    private Cod cod = new Cod();
    private BigDecimal prepaidDiscountPercent = BigDecimal.ZERO;

    public Gst getGst() { return gst; }
    public void setGst(Gst gst) { this.gst = gst; }
    public Cod getCod() { return cod; }
    public void setCod(Cod cod) { this.cod = cod; }
    public BigDecimal getPrepaidDiscountPercent() { return prepaidDiscountPercent; }
    public void setPrepaidDiscountPercent(BigDecimal p) { this.prepaidDiscountPercent = p; }

    public static class Gst {
        private BigDecimal defaultRatePercent = BigDecimal.ZERO;
        private Map<String, BigDecimal> rates = new HashMap<>();

        public BigDecimal getDefaultRatePercent() { return defaultRatePercent; }
        public void setDefaultRatePercent(BigDecimal r) { this.defaultRatePercent = r; }
        public Map<String, BigDecimal> getRates() { return rates; }
        public void setRates(Map<String, BigDecimal> rates) { this.rates = rates; }

        /** Rate for a tax category, falling back to the default rate for unmapped categories. */
        public BigDecimal rateFor(String category) {
            if (category == null) return defaultRatePercent;
            return rates.getOrDefault(category, defaultRatePercent);
        }
    }

    public static class Cod {
        private BigDecimal fee = BigDecimal.ZERO;
        private BigDecimal maxOrderTotal;

        public BigDecimal getFee() { return fee; }
        public void setFee(BigDecimal fee) { this.fee = fee; }
        public BigDecimal getMaxOrderTotal() { return maxOrderTotal; }
        public void setMaxOrderTotal(BigDecimal m) { this.maxOrderTotal = m; }
    }
}
```

- [ ] **Step 6: Add the config block to `application.yml`**

Append under the existing top-level `avna:` key (sibling of `jwt:`) — note comments documenting that these are the values the CA confirms:

```yaml
avna:
  # ... existing jwt block stays as-is ...
  pricing:
    # GST is inclusive in displayed prices. Rates per product tax_category.
    # CONFIRM EXACT RATES WITH CA before go-live; change here + restart, no code change.
    gst:
      default-rate-percent: 18
      rates:
        GEMSTONE_JEWELLERY: 3
    cod:
      fee: 50
      max-order-total: 5000
    prepaid-discount-percent: 5
```

- [ ] **Step 7: Write the config-binding integration test**

Create `PricingPropertiesIT.java` (needs the Spring context; extend `AbstractIntegrationTest`):

```java
package com.avnagems.api.common;

import com.avnagems.api.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import static org.assertj.core.api.Assertions.assertThat;

class PricingPropertiesIT extends AbstractIntegrationTest {

    @Autowired PricingProperties pricing;

    @Test
    void bindsGstRatesWithDefaultFallback() {
        assertThat(pricing.getGst().rateFor("GEMSTONE_JEWELLERY")).isEqualByComparingTo("3");
        assertThat(pricing.getGst().rateFor("SOMETHING_ELSE")).isEqualByComparingTo("18");
    }

    @Test
    void bindsCodAndPrepaidValues() {
        assertThat(pricing.getCod().getFee()).isEqualByComparingTo("50");
        assertThat(pricing.getCod().getMaxOrderTotal()).isEqualByComparingTo("5000");
        assertThat(pricing.getPrepaidDiscountPercent()).isEqualByComparingTo("5");
    }
}
```

- [ ] **Step 8: Run both new suites**

Run: `cd backend && JAVA_HOME=/opt/homebrew/opt/openjdk@17 TESTCONTAINERS_DOCKER_SOCKET_OVERRIDE=/var/run/docker.sock ./mvnw test -Dtest=PricingUtilTest,PricingPropertiesIT`
Expected: PASS (6 tests total).

- [ ] **Step 9: Commit**

```bash
git add backend/src/main/java/com/avnagems/api/common/PricingProperties.java \
        backend/src/main/java/com/avnagems/api/common/PricingUtil.java \
        backend/src/main/resources/application.yml \
        backend/src/test/java/com/avnagems/api/common/PricingUtilTest.java \
        backend/src/test/java/com/avnagems/api/common/PricingPropertiesIT.java
git commit -m "feat(pricing): config-driven GST rates, COD fee/cap, prepaid discount

Co-Authored-By: Claude Opus 4.8 <noreply@anthropic.com>"
```

---

## Task 3: Address book (entity, service, CRUD API)

**Files:**
- Create: `backend/src/main/java/com/avnagems/api/account/Address.java`, `AddressRepository.java`, `AddressService.java`, `AddressController.java`
- Create: `backend/src/main/java/com/avnagems/api/account/dto/AddressDto.java`, `dto/AddressWriteRequest.java`
- Test: `backend/src/test/java/com/avnagems/api/account/AddressApiIT.java`

**Interfaces:**
- Consumes: `PricingProperties` (no); authenticated user id via `principal`.
- Produces:
  - `AddressService.list(Long userId) -> List<AddressDto>`
  - `AddressService.create(Long userId, AddressWriteRequest) -> AddressDto`
  - `AddressService.get(Long userId, Long addressId) -> Address` (throws `ApiException(404, "ADDRESS_NOT_FOUND")` if missing or not owned) — used by OrderService in Task 7.
  - Endpoints: `GET /api/addresses`, `POST /api/addresses`, `DELETE /api/addresses/{id}`.
  - `AddressDto(Long id, String name, String line1, String line2, String city, String state, String pincode, String phone, boolean isDefault)`.
  - `AddressWriteRequest(String name, String line1, String line2, String city, String state, String pincode, String phone, boolean makeDefault)`.

- [ ] **Step 1: Write the entity, repository, DTOs**

`Address.java` — JPA entity mapping the `addresses` table (fields: id, userId as plain `Long user_id` column, name, line1, line2, city, state, pincode, phone, isDefault, createdAt `Instant`). Use `@Column(name=...)` for snake_case. Getters/setters in the style of `ProductVariant`.

`AddressRepository.java`:

```java
package com.avnagems.api.account;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AddressRepository extends JpaRepository<Address, Long> {
    List<Address> findByUserIdOrderByIsDefaultDescIdDesc(Long userId);
    Optional<Address> findByIdAndUserId(Long id, Long userId);
    List<Address> findByUserIdAndIsDefaultTrue(Long userId);
}
```

`dto/AddressDto.java` and `dto/AddressWriteRequest.java` as records with the fields listed in Interfaces. Add jakarta validation on the write request: `@NotBlank` on name/line1/city/state/phone; `@Pattern(regexp = "^[1-9][0-9]{5}$", message = "invalid pincode")` on pincode; `@Pattern(regexp = "^[0-9]{10}$")` on phone.

- [ ] **Step 2: Write the failing API test**

Create `AddressApiIT.java`. Follow the auth-token helper used in `catalog/admin/AdminProductIT.java` (open it to copy how it registers a user and obtains a Bearer token via `TestRestTemplate`). Assert:

```java
// after registering + logging in as a CUSTOMER and getting a bearer token:
// 1. GET /api/addresses -> 200, empty list
// 2. POST /api/addresses {valid body, makeDefault=true} -> 201, returns dto with isDefault=true
// 3. GET /api/addresses -> 200, one item
// 4. POST a second address makeDefault=true -> first address is no longer default (only one default)
// 5. POST invalid pincode "12" -> 400 with code VALIDATION_ERROR (existing handler)
// 6. DELETE /api/addresses/{id} owned -> 204; DELETE someone-else's id -> 404 ADDRESS_NOT_FOUND
```

Write these as concrete `@Test` methods using `TestRestTemplate` with an `Authorization` header, asserting `getStatusCode()` and body fields with AssertJ. (Reuse the exact bearer-token acquisition pattern from `AdminProductIT`.)

- [ ] **Step 3: Run to verify it fails**

Run: `cd backend && JAVA_HOME=/opt/homebrew/opt/openjdk@17 TESTCONTAINERS_DOCKER_SOCKET_OVERRIDE=/var/run/docker.sock ./mvnw test -Dtest=AddressApiIT`
Expected: FAIL (404s / no controller).

- [ ] **Step 4: Implement service + controller**

`AddressService.java` — `@Service`, methods `@Transactional`:
- `list`: map `findByUserIdOrderByIsDefaultDescIdDesc`.
- `create`: if `makeDefault`, clear existing defaults (`findByUserIdAndIsDefaultTrue` → set false → save); persist new; return dto.
- `get`: `findByIdAndUserId(...).orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ADDRESS_NOT_FOUND", "Address not found"))`.
- `delete(Long userId, Long id)`: load via `get`, then `repo.delete(entity)`.

`AddressController.java`:

```java
@RestController
@RequestMapping("/api/addresses")
public class AddressController {
    private final AddressService service;
    public AddressController(AddressService service) { this.service = service; }

    @GetMapping
    public List<AddressDto> list(Principal principal) {
        return service.list(Long.valueOf(principal.getName()));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public AddressDto create(Principal principal, @Valid @RequestBody AddressWriteRequest req) {
        return service.create(Long.valueOf(principal.getName()), req);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(Principal principal, @PathVariable Long id) {
        service.delete(Long.valueOf(principal.getName()), id);
    }
}
```

Confirm `GlobalExceptionHandler` already maps `MethodArgumentNotValidException` to `VALIDATION_ERROR` (it should from Phase 1). If the code differs, use whatever code that handler already emits and adjust the test assertion in Step 2 to match — do not add a new handler.

- [ ] **Step 5: Run to verify it passes**

Run: `cd backend && JAVA_HOME=/opt/homebrew/opt/openjdk@17 TESTCONTAINERS_DOCKER_SOCKET_OVERRIDE=/var/run/docker.sock ./mvnw test -Dtest=AddressApiIT`
Expected: PASS.

- [ ] **Step 6: Commit**

```bash
git add backend/src/main/java/com/avnagems/api/account backend/src/test/java/com/avnagems/api/account
git commit -m "feat(account): address book CRUD with single-default invariant

Co-Authored-By: Claude Opus 4.8 <noreply@anthropic.com>"
```

---

## Task 4: Cart domain + API

**Files:**
- Create: `backend/src/main/java/com/avnagems/api/cart/Cart.java`, `CartItem.java`, `CartRepository.java`, `CartService.java`, `CartController.java`
- Create: `backend/src/main/java/com/avnagems/api/cart/dto/CartDto.java`, `dto/CartItemDto.java`, `dto/AddItemRequest.java`, `dto/UpdateItemRequest.java`
- Test: `backend/src/test/java/com/avnagems/api/cart/CartApiIT.java`

**Interfaces:**
- Consumes: `ProductVariant`/`ProductRepository` from catalog (`variant.getSellingPrice()`, `getMrp()`, `getStockQty()`, `getLabel()`, `getSku()`, `getProduct().getName()`, `getProduct().getSlug()`); look up variants via a new `VariantRepository` (create it in this task) `findById`.
- Produces:
  - `CartService.getOrCreate(Long userId) -> Cart` (entity, used by OrderService in Task 7)
  - `CartService.view(Long userId) -> CartDto`
  - `CartService.addItem(Long userId, AddItemRequest) -> CartDto`
  - `CartService.updateItem(Long userId, Long variantId, int qty) -> CartDto` (qty 0 removes)
  - `CartService.removeItem(Long userId, Long variantId) -> CartDto`
  - `CartService.clear(Cart cart)` (used post-order in Task 7)
  - Endpoints: `GET /api/cart`, `POST /api/cart/items {variantId, qty}`, `PATCH /api/cart/items/{variantId} {qty}`, `DELETE /api/cart/items/{variantId}`.
  - `CartItemDto(Long variantId, String productName, String productSlug, String variantLabel, String sku, BigDecimal unitMrp, BigDecimal unitSellingPrice, int qty, int stockQty, BigDecimal lineTotal, boolean inStock)`.
  - `CartDto(List<CartItemDto> items, int itemCount, BigDecimal subtotal)` where `itemCount` = sum of qty, `subtotal` = sum of `lineTotal` (unit selling price × qty, recomputed server-side).

**Design notes for the implementer:**
- `Cart` `@OneToMany(mappedBy="cart", cascade=ALL, orphanRemoval=true)` `List<CartItem> items`. `CartItem` holds `@ManyToOne ProductVariant variant` and `int qty` only — **never** stores price (price always read live from the variant).
- `addItem`: if a `cart_item` for that variant exists, increment qty; else insert. Reject unknown variant → `ApiException(404,"VARIANT_NOT_FOUND")`. Reject `qty <= 0` on add → `ApiException(400,"INVALID_QTY")`. Do **not** block adding above stock here (stock is enforced at checkout, Task 7); instead surface `inStock`/`stockQty` in the DTO so the UI can warn.
- All service methods `@Transactional`; the read/view path `@Transactional(readOnly=true)` and must map inside the tx (lazy `variant.getProduct()`).

- [ ] **Step 1: Write the failing API test**

Create `CartApiIT.java`. Seed a couple of products/variants directly via repositories in `@BeforeEach` (copy the `make(...)` helper from `catalog/ProductListingIT.java`). Acquire a customer bearer token (as in Task 3). Assert:

```
1. GET /api/cart -> 200, empty items, itemCount 0, subtotal 0.00
2. POST /api/cart/items {variantId=V, qty=2} -> 200, itemCount 2, subtotal = 2*sellingPrice
3. POST same variant qty=1 -> qty becomes 3 (merge, not duplicate row)
4. PATCH /api/cart/items/V {qty=1} -> qty 1
5. PATCH /api/cart/items/V {qty=0} -> item removed, empty cart
6. POST unknown variantId -> 404 VARIANT_NOT_FOUND
7. DELETE /api/cart/items/V -> item gone
8. cart is per-user: a second user's GET /api/cart is empty and unaffected
```

- [ ] **Step 2: Run to verify it fails**

Run: `cd backend && JAVA_HOME=/opt/homebrew/opt/openjdk@17 TESTCONTAINERS_DOCKER_SOCKET_OVERRIDE=/var/run/docker.sock ./mvnw test -Dtest=CartApiIT`
Expected: FAIL.

- [ ] **Step 3: Implement entities, repository, DTOs, service, controller**

Implement per the Interfaces + Design notes above. `CartRepository.findByUserId(Long)`; `getOrCreate` creates+saves an empty `Cart` when absent. `VariantRepository extends JpaRepository<ProductVariant, Long>`. Map `lineTotal = unitSellingPrice.multiply(qty)` with scale 2 HALF_UP; `subtotal` = sum of lineTotals; `inStock = stockQty >= qty`.

`CartController` mirrors `AddressController`'s principal handling. `UpdateItemRequest(int qty)`, `AddItemRequest(Long variantId, int qty)` as records (`@NotNull variantId`).

- [ ] **Step 4: Run to verify it passes**

Run: `cd backend && JAVA_HOME=/opt/homebrew/opt/openjdk@17 TESTCONTAINERS_DOCKER_SOCKET_OVERRIDE=/var/run/docker.sock ./mvnw test -Dtest=CartApiIT`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add backend/src/main/java/com/avnagems/api/cart backend/src/test/java/com/avnagems/api/cart
git commit -m "feat(cart): server-side per-user cart with live price recompute

Co-Authored-By: Claude Opus 4.8 <noreply@anthropic.com>"
```

---

## Task 5: Order domain (entities, enums, repository)

**Files:**
- Create: `backend/src/main/java/com/avnagems/api/order/Order.java`, `OrderItem.java`, `OrderStatus.java`, `PaymentMode.java`, `OrderRepository.java`
- Test: `backend/src/test/java/com/avnagems/api/order/OrderRepositoryIT.java`

**Interfaces:**
- Produces:
  - `enum PaymentMode { COD, ONLINE }`
  - `enum OrderStatus { COD_CONFIRMED, PENDING_PAYMENT, PAID, CANCELLED, FULFILLED, SHIPPED, DELIVERED, COD_SETTLED, REFUNDED }` (Phase 3 only ever sets `COD_CONFIRMED`; the rest exist for later phases but add no logic now).
  - `Order` entity with fields: id, userId, status (`@Enumerated(EnumType.STRING)`), paymentMode (STRING), subtotal, gstAmount, codFee, prepaidDiscount, total, ship* snapshot fields, createdAt `Instant`, and `@OneToMany(mappedBy="order", cascade=ALL, orphanRemoval=true) List<OrderItem> items` with an `addItem(OrderItem)` helper.
  - `OrderItem` entity: id, order (`@ManyToOne`), variant (`@ManyToOne ProductVariant`), productName, variantLabel, sku, qty, unitMrp, unitSellingPrice, gstRatePercent, lineTotal.
  - `OrderRepository extends JpaRepository<Order, Long>`: `List<Order> findByUserIdOrderByIdDesc(Long userId)`; `Optional<Order> findByIdAndUserId(Long id, Long userId)`.

- [ ] **Step 1: Write the failing repository test**

Create `OrderRepositoryIT.java`: build an `Order` with two `OrderItem`s (via `addItem`), set all money fields + ship snapshot + `status=COD_CONFIRMED`, `paymentMode=COD`, save via repo, then:
- `findByIdAndUserId` returns it with 2 items and enums round-tripped as strings;
- `findByUserIdOrderByIdDesc` returns newest first;
- `findByIdAndUserId(id, otherUserId)` is empty.

- [ ] **Step 2: Run to verify it fails**

Run: `cd backend && JAVA_HOME=/opt/homebrew/opt/openjdk@17 TESTCONTAINERS_DOCKER_SOCKET_OVERRIDE=/var/run/docker.sock ./mvnw test -Dtest=OrderRepositoryIT`
Expected: FAIL (types don't exist).

- [ ] **Step 3: Implement enums + entities + repository**

Implement per Interfaces. Enums stored as strings. `OrderItem` never lazy-needed outside a tx in tests here, but reads in Task 7 are `@Transactional`.

- [ ] **Step 4: Run to verify it passes**

Run: `cd backend && JAVA_HOME=/opt/homebrew/opt/openjdk@17 TESTCONTAINERS_DOCKER_SOCKET_OVERRIDE=/var/run/docker.sock ./mvnw test -Dtest=OrderRepositoryIT`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add backend/src/main/java/com/avnagems/api/order backend/src/test/java/com/avnagems/api/order/OrderRepositoryIT.java
git commit -m "feat(order): order + order_item entities, status/payment enums, repository

Co-Authored-By: Claude Opus 4.8 <noreply@anthropic.com>"
```

---

## Task 6: `OrderPricingService` — the config-driven quote engine

**Files:**
- Create: `backend/src/main/java/com/avnagems/api/order/PriceBreakdown.java`, `OrderPricingService.java`
- Test: `backend/src/test/java/com/avnagems/api/order/OrderPricingServiceTest.java`

**Interfaces:**
- Consumes: `PricingProperties`, `PricingUtil.inclusiveGstComponent`, cart items (as a small input record so this class needs no DB).
- Produces:
  - `record PriceBreakdown(BigDecimal subtotal, BigDecimal gstAmount, BigDecimal codFee, BigDecimal prepaidDiscount, BigDecimal total, boolean codAllowed)`
  - `record PricedLine(BigDecimal unitSellingPrice, int qty, String taxCategory)`
  - `OrderPricingService.quote(List<PricedLine> lines, PaymentMode mode) -> PriceBreakdown`

**Pricing rules (authoritative — implement exactly):**
- `subtotal` = Σ `unitSellingPrice × qty` (2dp HALF_UP). GST-inclusive.
- `gstAmount` = Σ over lines of `PricingUtil.inclusiveGstComponent(unitSellingPrice × qty, gst.rateFor(taxCategory))` (2dp). This is a breakout *within* subtotal, not added on top.
- `codAllowed` = `cod.maxOrderTotal == null || subtotal <= cod.maxOrderTotal`.
- For `mode == COD`: `codFee = cod.fee`, `prepaidDiscount = 0.00`, `total = subtotal + codFee`.
- For `mode == ONLINE`: `codFee = 0.00`, `prepaidDiscount = round(subtotal × prepaidDiscountPercent / 100, 2 HALF_UP)`, `total = subtotal − prepaidDiscount`. (Display-only in Phase 3.)
- All money fields scale 2.

- [ ] **Step 1: Write the failing unit test**

Create `OrderPricingServiceTest.java`. Construct `PricingProperties` in-code (no Spring): set gst default 18, rates `{GEMSTONE_JEWELLERY:3}`, cod fee 50, maxOrderTotal 5000, prepaid 5. Instantiate `new OrderPricingService(props)`. Cases:

```java
// Line A: 1030 x1 @GEMSTONE(3%) ; Line B: 1180 x1 @OTHER(18% default)
// subtotal = 2210.00 ; gst = 30.00 + 180.00 = 210.00
// COD: codFee 50, prepaid 0, total 2260.00, codAllowed true (2210<=5000)
// ONLINE: codFee 0, prepaid = round(2210*5/100)=110.50, total 2099.50
// codAllowed false when subtotal > 5000 (e.g. line 6000 x1)
```

Assert each field with `isEqualByComparingTo`.

- [ ] **Step 2: Run to verify it fails**

Run: `cd backend && JAVA_HOME=/opt/homebrew/opt/openjdk@17 ./mvnw test -Dtest=OrderPricingServiceTest`
Expected: FAIL (class missing). Plain unit test, no Docker.

- [ ] **Step 3: Implement `PriceBreakdown`, `PricedLine`, `OrderPricingService`**

`OrderPricingService` is a `@Service` with constructor-injected `PricingProperties`. Implement the rules above. Keep `PricedLine` a nested/`public record` in `OrderPricingService` or its own file — your choice, but expose it for Task 7.

- [ ] **Step 4: Run to verify it passes**

Run: `cd backend && JAVA_HOME=/opt/homebrew/opt/openjdk@17 ./mvnw test -Dtest=OrderPricingServiceTest`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add backend/src/main/java/com/avnagems/api/order/PriceBreakdown.java \
        backend/src/main/java/com/avnagems/api/order/OrderPricingService.java \
        backend/src/test/java/com/avnagems/api/order/OrderPricingServiceTest.java
git commit -m "feat(order): config-driven pricing engine (GST breakout, COD fee, prepaid)

Co-Authored-By: Claude Opus 4.8 <noreply@anthropic.com>"
```

---

## Task 7: `OrderService` — place COD order + checkout quote + order reads

**Files:**
- Create: `backend/src/main/java/com/avnagems/api/order/OrderService.java`, `OrderController.java`
- Create: `backend/src/main/java/com/avnagems/api/order/dto/PlaceOrderRequest.java`, `dto/OrderDto.java`, `dto/OrderItemDto.java`, `dto/OrderSummaryDto.java`, `dto/CheckoutQuoteDto.java`
- Modify: `backend/src/main/java/com/avnagems/api/cart/CartService.java` (expose `getOrCreate` + `clear` if not already public from Task 4)
- Test: `backend/src/test/java/com/avnagems/api/order/CheckoutIT.java`

**Interfaces:**
- Consumes: `CartService.getOrCreate/clear`, `AddressService.get`, `OrderPricingService.quote`, `VariantRepository`, `ProductRepository` (to recompute denormalized stock).
- Produces:
  - `OrderService.quote(Long userId, PaymentMode mode) -> CheckoutQuoteDto` — prices the current cart, no writes.
  - `OrderService.placeCod(Long userId, PlaceOrderRequest) -> OrderDto`
  - `OrderService.list(Long userId) -> List<OrderSummaryDto>`
  - `OrderService.get(Long userId, Long orderId) -> OrderDto`
  - Endpoints: `POST /api/checkout/quote {paymentMode}` , `POST /api/orders {addressId, paymentMode}`, `GET /api/orders`, `GET /api/orders/{id}`.
  - `PlaceOrderRequest(Long addressId, PaymentMode paymentMode)` (`@NotNull` both).
  - `CheckoutQuoteDto(List<CartItemDto> items, PriceBreakdown breakdown)` — reuse `CartItemDto` from Task 4.
  - `OrderDto(Long id, String status, String paymentMode, BigDecimal subtotal, BigDecimal gstAmount, BigDecimal codFee, BigDecimal prepaidDiscount, BigDecimal total, ShipTo shipTo, List<OrderItemDto> items, Instant createdAt)` with nested `ShipTo(name,line1,line2,city,state,pincode,phone)`.
  - `OrderItemDto(String productName, String variantLabel, String sku, int qty, BigDecimal unitMrp, BigDecimal unitSellingPrice, BigDecimal lineTotal)`.
  - `OrderSummaryDto(Long id, String status, String paymentMode, BigDecimal total, int itemCount, Instant createdAt)`.

**`placeCod` algorithm (implement exactly, all inside one `@Transactional` method):**
1. Load cart via `CartService.getOrCreate(userId)`. If it has no items → `ApiException(400,"CART_EMPTY")`.
2. Load + own-check the address via `AddressService.get(userId, addressId)` (throws 404 if not owned).
3. Reject `paymentMode != COD` → `ApiException(400,"ONLINE_NOT_AVAILABLE","Online payment is not available yet")`. (Online is Phase 4.)
4. Build `PricedLine`s from cart items (unit selling price read live from each variant; `taxCategory` from `variant.getProduct().getTaxCategory()`). Call `OrderPricingService.quote(lines, COD)`.
5. If `!breakdown.codAllowed()` → `ApiException(422,"COD_NOT_ALLOWED","Cash on delivery is not available for this order value")`.
6. **Stock guard per line**, using an atomic conditional update on `product_variants` (add to `VariantRepository`):
   ```java
   @Modifying
   @Query("update ProductVariant v set v.stockQty = v.stockQty - :qty where v.id = :id and v.stockQty >= :qty")
   int decrementStock(@Param("id") Long id, @Param("qty") int qty);
   ```
   If any line's `decrementStock` returns 0 → throw `ApiException(409,"OUT_OF_STOCK","<productName> is out of stock")` (the surrounding `@Transactional` rolls back all prior decrements).
7. Build the `Order` (status `COD_CONFIRMED`, mode `COD`, all breakdown money fields, ship* snapshot copied from the address) + one `OrderItem` per cart line (snapshot productName/variantLabel/sku/unitMrp/unitSellingPrice/qty, `gstRatePercent = gst.rateFor(taxCategory)`, `lineTotal`). Save.
8. Recompute denormalized stock on each affected product: reload product, call existing `product.recomputeDenormalized()`, save (matches the Phase 2 admin-write pattern).
9. Clear the cart (`CartService.clear(cart)`).
10. Return `OrderDto`.

- [ ] **Step 1: Write the failing checkout integration test**

Create `CheckoutIT.java`. Seed products/variants (with known stock, prices, and one product's `taxCategory` left default = GEMSTONE, another set to a non-mapped category to hit 18%). Register a customer, get token, create an address, add items to cart. Assert:

```
1. POST /api/checkout/quote {COD} -> 200, breakdown.codFee=50, total=subtotal+50, gstAmount matches expected backout, items listed
2. POST /api/orders {addressId, COD} -> 201, OrderDto.status=COD_CONFIRMED, total correct, ship snapshot matches address, items snapshotted
3. variant stock decremented by ordered qty; product total_stock recomputed
4. cart is now empty (GET /api/cart)
5. GET /api/orders -> one summary, itemCount correct
6. GET /api/orders/{id} -> full dto; GET as a different user -> 404 ORDER_NOT_FOUND
7. POST /api/orders {ONLINE} -> 400 ONLINE_NOT_AVAILABLE
8. Empty cart -> POST /api/orders -> 400 CART_EMPTY
9. Order qty > stock -> 409 OUT_OF_STOCK and NO stock change / NO order created (verify rollback)
10. COD above cap (seed a >5000 line) -> 422 COD_NOT_ALLOWED
```

- [ ] **Step 2: Run to verify it fails**

Run: `cd backend && JAVA_HOME=/opt/homebrew/opt/openjdk@17 TESTCONTAINERS_DOCKER_SOCKET_OVERRIDE=/var/run/docker.sock ./mvnw test -Dtest=CheckoutIT`
Expected: FAIL.

- [ ] **Step 3: Implement DTOs, service, controller**

Implement per Interfaces + algorithm. `list`/`get`/`quote` are `@Transactional(readOnly=true)`; `placeCod` is `@Transactional`. Add `ORDER_NOT_FOUND` in `get` via `findByIdAndUserId(...).orElseThrow`. Ensure `@Modifying` query method has `@Transactional` context (it runs inside `placeCod`).

- [ ] **Step 4: Run to verify it passes**

Run: `cd backend && JAVA_HOME=/opt/homebrew/opt/openjdk@17 TESTCONTAINERS_DOCKER_SOCKET_OVERRIDE=/var/run/docker.sock ./mvnw test -Dtest=CheckoutIT`
Expected: PASS.

- [ ] **Step 5: Run the whole backend suite**

Run: `cd backend && JAVA_HOME=/opt/homebrew/opt/openjdk@17 TESTCONTAINERS_DOCKER_SOCKET_OVERRIDE=/var/run/docker.sock ./mvnw test`
Expected: BUILD SUCCESS, all prior + new tests green.

- [ ] **Step 6: Commit**

```bash
git add backend/src/main/java/com/avnagems/api/order backend/src/main/java/com/avnagems/api/cart/CartService.java \
        backend/src/test/java/com/avnagems/api/order/CheckoutIT.java
git commit -m "feat(order): COD checkout with stock guard, quote endpoint, order history

Co-Authored-By: Claude Opus 4.8 <noreply@anthropic.com>"
```

---

## Task 8: Admin — persist `tax_category` on product writes

**Files:**
- Modify: `backend/src/main/java/com/avnagems/api/catalog/dto/ProductWriteRequest.java`
- Modify: `backend/src/main/java/com/avnagems/api/catalog/admin/AdminCatalogService.java`
- Test: `backend/src/test/java/com/avnagems/api/catalog/admin/AdminProductIT.java` (extend existing)

**Interfaces:**
- Produces: `ProductWriteRequest` gains `String taxCategory` (nullable → defaults to `GEMSTONE_JEWELLERY` when null/blank). Admin create/update sets `product.setTaxCategory(...)`.

- [ ] **Step 1: Add a failing assertion to `AdminProductIT`**

Add a test: admin creates a product with `taxCategory="OTHER"` → GET product detail (or re-fetch) reflects it; create with `taxCategory` omitted → stored value is `GEMSTONE_JEWELLERY`. (If `ProductDetail`/`ProductSummary` DTOs don't currently expose tax category, assert via `ProductRepository` in the test rather than widening the public DTO — keep tax category out of the public storefront payload; it's an admin/internal concern.)

- [ ] **Step 2: Run to verify it fails**

Run: `cd backend && JAVA_HOME=/opt/homebrew/opt/openjdk@17 TESTCONTAINERS_DOCKER_SOCKET_OVERRIDE=/var/run/docker.sock ./mvnw test -Dtest=AdminProductIT`
Expected: FAIL.

- [ ] **Step 3: Implement**

Add `taxCategory` to `ProductWriteRequest`. In `AdminCatalogService` create+update, set `product.setTaxCategory( (req.taxCategory()==null || req.taxCategory().isBlank()) ? "GEMSTONE_JEWELLERY" : req.taxCategory() )`. Extract `"GEMSTONE_JEWELLERY"` to a shared constant (there's now a third use — put it on `Product` as `public static final String DEFAULT_TAX_CATEGORY` and reference it from the entity default, admin service, and migration comment).

- [ ] **Step 4: Run to verify it passes**

Run: `cd backend && JAVA_HOME=/opt/homebrew/opt/openjdk@17 TESTCONTAINERS_DOCKER_SOCKET_OVERRIDE=/var/run/docker.sock ./mvnw test -Dtest=AdminProductIT`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add backend/src/main/java/com/avnagems/api/catalog backend/src/test/java/com/avnagems/api/catalog/admin/AdminProductIT.java
git commit -m "feat(admin): set product tax_category on create/update

Co-Authored-By: Claude Opus 4.8 <noreply@anthropic.com>"
```

---

## Task 9: Frontend — cart & orders API clients

**Files:**
- Create: `frontend/src/api/cart.ts`, `frontend/src/api/orders.ts`
- Test: `frontend/src/api/cart.test.ts`

**Interfaces:**
- Consumes: `api<T>` + `tokenStore` from `frontend/src/api/client.ts` (existing; `api` attaches the bearer token automatically).
- Produces (types mirror backend DTOs; money = `number`):
  - `cart.ts`: `CartItem`, `Cart`, `getCart()`, `addToCart(variantId, qty)`, `updateCartItem(variantId, qty)`, `removeCartItem(variantId)`.
  - `orders.ts`: `Address`, `AddressInput`, `listAddresses()`, `createAddress(input)`, `deleteAddress(id)`; `CheckoutQuote`, `getQuote(paymentMode)`, `placeOrder(addressId, paymentMode)`; `OrderSummary`, `Order`, `listOrders()`, `getOrder(id)`. `PaymentMode = 'COD' | 'ONLINE'`.

- [ ] **Step 1: Write the failing test**

Create `cart.test.ts` (vitest, node env — no jsdom needed). Mock `../api/client`'s `api` and assert each function calls the right path/method/body, e.g.:

```ts
import { vi, describe, it, expect, beforeEach } from 'vitest'
import * as client from './client'
import { addToCart, getCart, updateCartItem } from './cart'

vi.mock('./client', () => ({ api: vi.fn(), tokenStore: { get: vi.fn() } }))

describe('cart api', () => {
  beforeEach(() => vi.clearAllMocks())

  it('getCart GETs /api/cart', async () => {
    (client.api as any).mockResolvedValue({ items: [], itemCount: 0, subtotal: 0 })
    await getCart()
    expect(client.api).toHaveBeenCalledWith('/api/cart')
  })

  it('addToCart POSTs variantId+qty', async () => {
    (client.api as any).mockResolvedValue({ items: [], itemCount: 0, subtotal: 0 })
    await addToCart(5, 2)
    expect(client.api).toHaveBeenCalledWith('/api/cart/items', { method: 'POST', body: { variantId: 5, qty: 2 } })
  })

  it('updateCartItem PATCHes qty', async () => {
    (client.api as any).mockResolvedValue({ items: [], itemCount: 0, subtotal: 0 })
    await updateCartItem(5, 3)
    expect(client.api).toHaveBeenCalledWith('/api/cart/items/5', { method: 'PATCH', body: { qty: 3 } })
  })
})
```

- [ ] **Step 2: Run to verify it fails**

Run: `cd frontend && npm test -- cart.test.ts`
Expected: FAIL (module not found).

- [ ] **Step 3: Implement `cart.ts` and `orders.ts`**

Match the shape of the existing `frontend/src/api/catalog.ts` (open it for the `api<T>` call convention and how it builds option objects). Money fields typed `number`.

- [ ] **Step 4: Run to verify it passes**

Run: `cd frontend && npm test -- cart.test.ts`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add frontend/src/api/cart.ts frontend/src/api/orders.ts frontend/src/api/cart.test.ts
git commit -m "feat(web): cart + orders API clients

Co-Authored-By: Claude Opus 4.8 <noreply@anthropic.com>"
```

---

## Task 10: Frontend — CartContext + header badge

**Files:**
- Create: `frontend/src/cart/CartContext.tsx`
- Modify: `frontend/src/App.tsx` (wrap routes in `<CartProvider>` inside `<AuthProvider>`)
- Modify: `frontend/src/components/StoreHeader.tsx` (cart link + count badge)
- Test: `frontend/src/cart/CartContext.test.tsx`

**Interfaces:**
- Consumes: `getCart/addToCart/updateCartItem/removeCartItem` (Task 9), `useAuth` (existing).
- Produces: `CartProvider`, `useCart(): { cart, itemCount, loading, refresh(), add(variantId, qty), update(variantId, qty), remove(variantId) }`. On mount / when the user becomes authenticated, load the cart; when logged out, cart is empty and no fetch is made.

- [ ] **Step 1: Write the failing test**

Create `CartContext.test.tsx` (first line `// @vitest-environment jsdom`; `import '@testing-library/jest-dom/vitest'`; explicit `afterEach(cleanup)` — this project's RTL convention). Mock `../api/cart` and `../auth/AuthContext`'s `useAuth` to return an authenticated user. Render a tiny probe component that calls `useCart()` and shows `itemCount`; assert it reflects a mocked `getCart` result, and that calling `add` triggers `addToCart` and updates the count.

- [ ] **Step 2: Run to verify it fails**

Run: `cd frontend && npm test -- CartContext.test.tsx`
Expected: FAIL.

- [ ] **Step 3: Implement `CartContext.tsx`; wire provider + header**

`useCart` mirrors the shape of the existing `useAuth` in `frontend/src/auth/AuthContext.tsx`. In `App.tsx`, nest `<CartProvider>` inside `<AuthProvider>` so it can read auth. In `StoreHeader.tsx`, add a Cart link showing `itemCount` when > 0 (guard `useCart` usage so it renders fine when count is 0).

- [ ] **Step 4: Run to verify it passes**

Run: `cd frontend && npm test -- CartContext.test.tsx`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add frontend/src/cart/CartContext.tsx frontend/src/App.tsx frontend/src/components/StoreHeader.tsx frontend/src/cart/CartContext.test.tsx
git commit -m "feat(web): cart context + header cart badge

Co-Authored-By: Claude Opus 4.8 <noreply@anthropic.com>"
```

---

## Task 11: Frontend — wire Add-to-Cart / Buy-Now

**Files:**
- Modify: `frontend/src/components/ProductCard.tsx`, `frontend/src/pages/ProductPage.tsx`
- Test: `frontend/src/pages/ProductPage.test.tsx` (extend existing)

**Interfaces:**
- Consumes: `useCart().add`, `useAuth` (to gate on login), `useNavigate` (react-router).
- Produces: Add-to-Cart calls `add(variantId, qty)` for the selected variant; Buy-Now does `add` then `navigate('/checkout')`. If not authenticated, both `navigate('/login?redirect=<path>')`. Sold-out variant keeps the button disabled (existing Phase 2 behavior preserved).

- [ ] **Step 1: Write the failing test**

Extend `ProductPage.test.tsx` (keep the existing jsdom/cleanup header). Mock `useCart` (spy on `add`) and `useAuth` (authenticated). Assert clicking **Add to Cart** calls `add` with the selected variant id and qty; when unauthenticated, it navigates to `/login`. (Mock `react-router`'s `useNavigate`.)

- [ ] **Step 2: Run to verify it fails**

Run: `cd frontend && npm test -- ProductPage.test.tsx`
Expected: FAIL.

- [ ] **Step 3: Implement wiring**

Wire the handlers in `ProductPage.tsx` and the card-level Add/Buy in `ProductCard.tsx`. Keep disabled-when-sold-out logic. Reuse existing button labels/styles from Phase 2 (`catalog.css`).

- [ ] **Step 4: Run to verify it passes**

Run: `cd frontend && npm test -- ProductPage.test.tsx`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add frontend/src/components/ProductCard.tsx frontend/src/pages/ProductPage.tsx frontend/src/pages/ProductPage.test.tsx
git commit -m "feat(web): wire add-to-cart and buy-now

Co-Authored-By: Claude Opus 4.8 <noreply@anthropic.com>"
```

---

## Task 12: Frontend — Cart page + Checkout page (COD)

**Files:**
- Create: `frontend/src/pages/CartPage.tsx`, `frontend/src/pages/CheckoutPage.tsx`, `frontend/src/components/AddressForm.tsx`
- Modify: `frontend/src/App.tsx` (add `/cart`, `/checkout` protected routes)
- Test: `frontend/src/pages/CheckoutPage.test.tsx`

**Interfaces:**
- Consumes: `useCart`, `listAddresses/createAddress`, `getQuote/placeOrder` (Task 9), `useNavigate`.
- Produces:
  - `/cart`: line items with qty steppers (calls `update`/`remove`), subtotal, "Proceed to checkout" → `/checkout`. Empty state with a link to `/shop`.
  - `/checkout`: address list (select or add via `AddressForm`), payment-mode UI where **COD is selectable and ONLINE is shown disabled with a "Coming soon" note**, a live price summary from `getQuote('COD')` (subtotal, GST included, COD fee, total), and a "Place order (COD)" button → `placeOrder(addressId,'COD')` → navigate to `/orders/{id}?placed=1`. Surface `COD_NOT_ALLOWED` / `OUT_OF_STOCK` errors inline using the `{code,message}` from `ApiClientError`.

- [ ] **Step 1: Write the failing test**

Create `CheckoutPage.test.tsx` (jsdom/cleanup header). Mock the orders API (`listAddresses` → one address; `getQuote` → a known breakdown; `placeOrder` → `{id: 42, ...}`) and `useCart`. Assert: the quote summary renders the COD fee and total; clicking **Place order** calls `placeOrder(addressId,'COD')` and navigates to `/orders/42`. Assert ONLINE option is disabled.

- [ ] **Step 2: Run to verify it fails**

Run: `cd frontend && npm test -- CheckoutPage.test.tsx`
Expected: FAIL.

- [ ] **Step 3: Implement pages + AddressForm; add routes**

Build `CartPage`, `CheckoutPage`, `AddressForm`. Use `formatInr` from `frontend/src/lib/format.ts` for money. Add `/cart` and `/checkout` to `App.tsx` wrapped in the existing `ProtectedRoute`. Style with `catalog.css` (extend if needed; keep the existing palette).

- [ ] **Step 4: Run to verify it passes**

Run: `cd frontend && npm test -- CheckoutPage.test.tsx`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add frontend/src/pages/CartPage.tsx frontend/src/pages/CheckoutPage.tsx frontend/src/components/AddressForm.tsx frontend/src/App.tsx frontend/src/pages/CheckoutPage.test.tsx frontend/src/components/catalog.css
git commit -m "feat(web): cart page and COD checkout

Co-Authored-By: Claude Opus 4.8 <noreply@anthropic.com>"
```

---

## Task 13: Frontend — order confirmation, history, detail

**Files:**
- Create: `frontend/src/pages/OrderConfirmationPage.tsx` (or fold into OrderDetailPage via `?placed=1`), `frontend/src/pages/OrdersPage.tsx`, `frontend/src/pages/OrderDetailPage.tsx`
- Modify: `frontend/src/App.tsx` (`/orders`, `/orders/:id` protected), `frontend/src/components/StoreHeader.tsx` (an "Orders" link when logged in)
- Test: `frontend/src/pages/OrdersPage.test.tsx`

**Interfaces:**
- Consumes: `listOrders/getOrder` (Task 9).
- Produces:
  - `/orders`: list of order summaries (id, date, status, total, item count), each linking to detail. Empty state.
  - `/orders/:id`: full order — status, ship-to, line items, price breakdown (subtotal, GST included, COD fee, total). When `?placed=1`, show a "Thank you, your COD order is confirmed" banner at top.

- [ ] **Step 1: Write the failing test**

Create `OrdersPage.test.tsx` (jsdom/cleanup header). Mock `listOrders` → two summaries; assert both render with totals via `formatInr` and link to `/orders/{id}`. Assert empty-state copy when the list is empty.

- [ ] **Step 2: Run to verify it fails**

Run: `cd frontend && npm test -- OrdersPage.test.tsx`
Expected: FAIL.

- [ ] **Step 3: Implement pages; add routes + header link**

Implement the three pages (confirmation banner keyed on `?placed=1`). Add routes + the header "Orders" link (visible only when authenticated).

- [ ] **Step 4: Run to verify it passes**

Run: `cd frontend && npm test -- OrdersPage.test.tsx`
Expected: PASS.

- [ ] **Step 5: Run the full frontend suite + build**

Run: `cd frontend && npm test && npm run build`
Expected: all tests pass; `npm run build` (tsc + vite) clean.

- [ ] **Step 6: Commit**

```bash
git add frontend/src/pages/OrdersPage.tsx frontend/src/pages/OrderDetailPage.tsx frontend/src/pages/OrderConfirmationPage.tsx \
        frontend/src/App.tsx frontend/src/components/StoreHeader.tsx frontend/src/pages/OrdersPage.test.tsx
git commit -m "feat(web): order confirmation, history, and detail pages

Co-Authored-By: Claude Opus 4.8 <noreply@anthropic.com>"
```

---

## Task 14: Full-stack verification + docs

**Files:**
- Modify: `README.md` (note the `dev` profile seeds catalog; document `avna.pricing` config keys)
- Modify: `docs/specs/2026-07-15-avna-gems-ecommerce-design.md` (mark Phase 3 scope done; note online payment deferred to Phase 4)

- [ ] **Step 1: Backend full suite**

Run: `cd backend && JAVA_HOME=/opt/homebrew/opt/openjdk@17 TESTCONTAINERS_DOCKER_SOCKET_OVERRIDE=/var/run/docker.sock ./mvnw test`
Expected: BUILD SUCCESS.

- [ ] **Step 2: Frontend full suite + build**

Run: `cd frontend && npm test && npm run build`
Expected: all green; build clean.

- [ ] **Step 3: Live smoke (COD happy path)**

With Colima up: `docker compose up -d`; start backend with `dev` profile (`-Dspring-boot.run.profiles=dev`) and `AVNA_JWT_SECRET` set; `npm run dev`. In the browser: register/login → add a product to cart → cart page → checkout → add an address → place COD order → land on confirmation → see it in `/orders` and open its detail. Also verify a curl on `GET /api/cart` without a token returns 401. Tear down after.

- [ ] **Step 4: Document config + commit**

Add an `avna.pricing` section to `README.md` listing each key and that GST rates must be confirmed with a CA. Update the design doc status. Commit:

```bash
git add README.md docs/specs/2026-07-15-avna-gems-ecommerce-design.md
git commit -m "docs: Phase 3 config keys, dev-profile seeding, status update

Co-Authored-By: Claude Opus 4.8 <noreply@anthropic.com>"
```

- [ ] **Step 5: Finish the branch**

Use the `superpowers:finishing-a-development-branch` skill. (Phases 1 & 2 were kept unmerged/stacked; expect the same choice unless told otherwise.)

---

## Notes & deviations from the spec (intentional)

- **Shipping address stored as flat snapshot columns** on `orders` (not JSONB as the design sketch showed). Flat columns are simpler to map, validate, and query, and there's exactly one snapshot per order. If a JSON snapshot is later needed, it's an additive migration.
- **Coupons deferred.** The design's order module mentions coupons; they need admin CRUD + validation and are out of Phase 3 scope. No `coupon_id`/`discount` columns added yet (additive later) — `subtotal` already reflects catalog MRP→selling discounts.
- **Online/prepaid path is display-only.** `OrderPricingService` computes the ONLINE breakdown so checkout can show "pay online and save ₹X", but `placeCod` rejects `ONLINE` with `ONLINE_NOT_AVAILABLE`. Razorpay wiring is Phase 4.
- **GST applies to the goods subtotal only**; the COD fee is added as a flat charge with no GST breakout in v1 (revisit with CA if the COD fee must carry GST).
- **`tax_category` is a free-form string keyed to config**, defaulting to `GEMSTONE_JEWELLERY`. Kept out of the public storefront DTOs (admin/internal concern). New categories = add a `rates` entry in config; unmapped categories fall back to the default rate.
