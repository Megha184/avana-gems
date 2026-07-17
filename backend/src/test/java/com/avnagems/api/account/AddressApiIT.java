package com.avnagems.api.account;

import com.avnagems.api.AbstractIntegrationTest;
import com.avnagems.api.auth.JwtService;
import com.avnagems.api.auth.Role;
import com.avnagems.api.auth.User;
import com.avnagems.api.auth.UserRepository;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.*;

import static org.assertj.core.api.Assertions.assertThat;

class AddressApiIT extends AbstractIntegrationTest {

    @Autowired TestRestTemplate rest;
    @Autowired UserRepository users;
    @Autowired AddressRepository addresses;
    @Autowired JwtService jwt;

    private String customerToken;
    private String otherCustomerToken;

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

    private Map<String, Object> validAddress(boolean makeDefault) {
        return Map.of(
                "name", "Home",
                "line1", "123 Main St",
                "line2", "",
                "city", "Jaipur",
                "state", "Rajasthan",
                "pincode", "302001",
                "phone", "9876543210",
                "makeDefault", makeDefault);
    }

    @BeforeEach
    void setUp() {
        addresses.deleteAll();
        users.deleteAll();
        customerToken = tokenFor("cust@avnagems.in", Role.CUSTOMER);
        otherCustomerToken = tokenFor("other@avnagems.in", Role.CUSTOMER);
    }

    @Test
    void listInitiallyEmpty() {
        ResponseEntity<List> res = rest.exchange("/api/addresses", HttpMethod.GET,
                auth(customerToken), List.class);
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(res.getBody()).isEmpty();
    }

    @Test
    void createReturnsDefaultAddress() {
        ResponseEntity<Map> res = rest.exchange("/api/addresses", HttpMethod.POST,
                body(validAddress(true), customerToken), Map.class);
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(res.getBody().get("isDefault")).isEqualTo(true);
        assertThat(res.getBody().get("name")).isEqualTo("Home");
    }

    @Test
    void listReturnsOneItemAfterCreate() {
        rest.exchange("/api/addresses", HttpMethod.POST, body(validAddress(true), customerToken), Map.class);
        ResponseEntity<List> res = rest.exchange("/api/addresses", HttpMethod.GET,
                auth(customerToken), List.class);
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(res.getBody()).hasSize(1);
    }

    @Test
    void onlyOneDefaultPerUser() {
        rest.exchange("/api/addresses", HttpMethod.POST, body(validAddress(true), customerToken), Map.class);
        rest.exchange("/api/addresses", HttpMethod.POST, body(validAddress(true), customerToken), Map.class);

        ResponseEntity<List> res = rest.exchange("/api/addresses", HttpMethod.GET,
                auth(customerToken), List.class);
        List<Map> addrs = res.getBody();
        assertThat(addrs).hasSize(2);
        long defaultCount = addrs.stream().filter(a -> Boolean.TRUE.equals(a.get("isDefault"))).count();
        assertThat(defaultCount).isEqualTo(1);
    }

    @Test
    void invalidPincodeReturns400() {
        Map<String, Object> bad = new java.util.HashMap<>(validAddress(false));
        bad.put("pincode", "12");
        ResponseEntity<Map> res = rest.exchange("/api/addresses", HttpMethod.POST,
                body(bad, customerToken), Map.class);
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(res.getBody().get("code")).isEqualTo("VALIDATION_ERROR");
    }

    @Test
    void deleteOwnedAddressReturns204() {
        Map created = rest.exchange("/api/addresses", HttpMethod.POST,
                body(validAddress(true), customerToken), Map.class).getBody();
        Integer id = (Integer) created.get("id");

        ResponseEntity<Void> res = rest.exchange("/api/addresses/" + id, HttpMethod.DELETE,
                auth(customerToken), Void.class);
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
    }

    @Test
    void deleteSomeoneElsesAddressReturns404() {
        Map created = rest.exchange("/api/addresses", HttpMethod.POST,
                body(validAddress(true), customerToken), Map.class).getBody();
        Integer id = (Integer) created.get("id");

        ResponseEntity<Map> res = rest.exchange("/api/addresses/" + id, HttpMethod.DELETE,
                auth(otherCustomerToken), Map.class);
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(res.getBody().get("code")).isEqualTo("ADDRESS_NOT_FOUND");
    }
}
