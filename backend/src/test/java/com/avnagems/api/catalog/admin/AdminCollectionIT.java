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
