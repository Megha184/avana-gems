package com.avnagems.api.catalog.admin;

import com.avnagems.api.AbstractIntegrationTest;
import com.avnagems.api.auth.Role;
import com.avnagems.api.auth.User;
import com.avnagems.api.auth.UserRepository;
import com.avnagems.api.auth.JwtService;
import com.avnagems.api.catalog.Product;
import com.avnagems.api.catalog.ProductRepository;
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
    @Autowired ProductRepository products;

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
    void duplicateSkuWithinRequestReturns409() {
        Map<String, Object> b = new java.util.HashMap<>(validProduct("dup-sku-prod", "DS-1"));
        b.put("variants", List.of(
                Map.of("label", "std", "mrp", 1000, "sellingPrice", 800, "stockQty", 5, "sku", "DS-1"),
                Map.of("label", "alt", "mrp", 1200, "sellingPrice", 900, "stockQty", 3, "sku", "DS-1")));
        ResponseEntity<Map> res = rest.exchange("/api/admin/products", HttpMethod.POST,
                body(b, adminToken), Map.class);
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(res.getBody().get("code")).isEqualTo("SKU_TAKEN");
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

    @Test
    void adminCreatesProductWithTaxCategoryPersistsIt() {
        Map<String, Object> req = new java.util.HashMap<>(validProduct("tax-cat-prod", "TAX-1"));
        req.put("taxCategory", "OTHER");
        ResponseEntity<Map> res = rest.exchange("/api/admin/products", HttpMethod.POST,
                body(req, adminToken), Map.class);
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        Integer id = (Integer) res.getBody().get("id");
        Product saved = products.findById(id.longValue()).orElseThrow();
        assertThat(saved.getTaxCategory()).isEqualTo("OTHER");
    }

    @Test
    void adminCreatesProductWithoutTaxCategoryDefaultsToGemstoneJewellery() {
        ResponseEntity<Map> res = rest.exchange("/api/admin/products", HttpMethod.POST,
                body(validProduct("no-tax-cat-prod", "TAX-2"), adminToken), Map.class);
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        Integer id = (Integer) res.getBody().get("id");
        Product saved = products.findById(id.longValue()).orElseThrow();
        assertThat(saved.getTaxCategory()).isEqualTo(Product.DEFAULT_TAX_CATEGORY);
    }

    @Test
    void updateKeepingSameSkuReturns200() {
        Map created = rest.exchange("/api/admin/products", HttpMethod.POST,
                body(validProduct("keep-sku", "KEEP-1"), adminToken), Map.class).getBody();
        Integer id = (Integer) created.get("id");

        Map<String, Object> update = new java.util.HashMap<>(validProduct("keep-sku", "KEEP-1"));
        update.put("name", "Admin Product Renamed");
        update.put("variants", List.of(
                Map.of("label", "std", "mrp", 1200, "sellingPrice", 950, "stockQty", 5, "sku", "KEEP-1")));
        ResponseEntity<Map> res = rest.exchange("/api/admin/products/" + id, HttpMethod.PUT,
                body(update, adminToken), Map.class);
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.OK);
        List<Map> variants = (List<Map>) res.getBody().get("variants");
        assertThat(variants).hasSize(1);
        assertThat(variants.get(0).get("sku")).isEqualTo("KEEP-1");
    }
}
