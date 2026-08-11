package com.avnagems.api.cart;

import com.avnagems.api.AbstractIntegrationTest;
import com.avnagems.api.auth.JwtService;
import com.avnagems.api.auth.Role;
import com.avnagems.api.auth.User;
import com.avnagems.api.auth.UserRepository;
import com.avnagems.api.catalog.Product;
import com.avnagems.api.catalog.ProductRepository;
import com.avnagems.api.catalog.ProductVariant;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.*;

import static org.assertj.core.api.Assertions.assertThat;

class CartApiIT extends AbstractIntegrationTest {

    @Autowired TestRestTemplate rest;
    @Autowired UserRepository users;
    @Autowired ProductRepository products;
    @Autowired CartRepository carts;
    @Autowired JwtService jwt;

    private String customerToken;
    private String otherCustomerToken;
    private Long variantId;

    private Product make(String slug, String sku, String selling, int stock) {
        Product p = new Product();
        p.setName("P " + slug);
        p.setSlug(slug);
        p.setActive(true);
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

    private HttpEntity<Void> auth(String token) {
        HttpHeaders h = new HttpHeaders();
        h.setBearerAuth(token);
        return new HttpEntity<>(h);
    }

    @BeforeEach
    void setUp() {
        carts.deleteAll();
        products.deleteAll();
        users.deleteAll();

        Product p = make("ruby", "R-1", "500", 10);
        p = products.save(p);
        variantId = p.getVariants().get(0).getId();

        customerToken = tokenFor("cust@avnagems.in", Role.CUSTOMER);
        otherCustomerToken = tokenFor("other@avnagems.in", Role.CUSTOMER);
    }

    @Test
    void emptyCartInitially() {
        ResponseEntity<Map> res = rest.exchange("/api/cart", HttpMethod.GET,
                auth(customerToken), Map.class);
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat((List) res.getBody().get("items")).isEmpty();
        assertThat(res.getBody().get("itemCount")).isEqualTo(0);
        assertThat(new BigDecimal(res.getBody().get("subtotal").toString()))
                .isEqualByComparingTo("0.00");
    }

    @Test
    void addItemComputesSubtotal() {
        ResponseEntity<Map> res = rest.exchange("/api/cart/items", HttpMethod.POST,
                body(Map.of("variantId", variantId, "qty", 2), customerToken), Map.class);
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(res.getBody().get("itemCount")).isEqualTo(2);
        assertThat(new BigDecimal(res.getBody().get("subtotal").toString()))
                .isEqualByComparingTo("1000.00");
    }

    @Test
    void addingSameVariantAgainMergesQty() {
        rest.exchange("/api/cart/items", HttpMethod.POST,
                body(Map.of("variantId", variantId, "qty", 2), customerToken), Map.class);
        ResponseEntity<Map> res = rest.exchange("/api/cart/items", HttpMethod.POST,
                body(Map.of("variantId", variantId, "qty", 1), customerToken), Map.class);

        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.OK);
        List<Map> items = (List<Map>) res.getBody().get("items");
        assertThat(items).hasSize(1);
        assertThat(items.get(0).get("qty")).isEqualTo(3);
    }

    @Test
    void patchUpdatesQty() {
        rest.exchange("/api/cart/items", HttpMethod.POST,
                body(Map.of("variantId", variantId, "qty", 2), customerToken), Map.class);
        ResponseEntity<Map> res = rest.exchange("/api/cart/items/" + variantId, HttpMethod.PATCH,
                body(Map.of("qty", 1), customerToken), Map.class);

        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.OK);
        List<Map> items = (List<Map>) res.getBody().get("items");
        assertThat(items).hasSize(1);
        assertThat(items.get(0).get("qty")).isEqualTo(1);
    }

    @Test
    void patchWithZeroQtyRemovesItem() {
        rest.exchange("/api/cart/items", HttpMethod.POST,
                body(Map.of("variantId", variantId, "qty", 2), customerToken), Map.class);
        ResponseEntity<Map> res = rest.exchange("/api/cart/items/" + variantId, HttpMethod.PATCH,
                body(Map.of("qty", 0), customerToken), Map.class);

        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat((List) res.getBody().get("items")).isEmpty();
        assertThat(res.getBody().get("itemCount")).isEqualTo(0);
    }

    @Test
    void addUnknownVariantReturns404() {
        ResponseEntity<Map> res = rest.exchange("/api/cart/items", HttpMethod.POST,
                body(Map.of("variantId", 999999L, "qty", 1), customerToken), Map.class);
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(res.getBody().get("code")).isEqualTo("VARIANT_NOT_FOUND");
    }

    @Test
    void deleteRemovesItem() {
        rest.exchange("/api/cart/items", HttpMethod.POST,
                body(Map.of("variantId", variantId, "qty", 2), customerToken), Map.class);
        ResponseEntity<Map> res = rest.exchange("/api/cart/items/" + variantId, HttpMethod.DELETE,
                auth(customerToken), Map.class);

        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat((List) res.getBody().get("items")).isEmpty();
    }

    @Test
    void cartIsPerUser() {
        rest.exchange("/api/cart/items", HttpMethod.POST,
                body(Map.of("variantId", variantId, "qty", 2), customerToken), Map.class);

        ResponseEntity<Map> res = rest.exchange("/api/cart", HttpMethod.GET,
                auth(otherCustomerToken), Map.class);
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat((List) res.getBody().get("items")).isEmpty();
        assertThat(res.getBody().get("itemCount")).isEqualTo(0);
    }
}
