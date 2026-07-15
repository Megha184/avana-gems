package com.avnagems.api.auth;

import com.avnagems.api.AbstractIntegrationTest;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

import static org.assertj.core.api.Assertions.assertThat;

class RegisterIT extends AbstractIntegrationTest {

    @Autowired TestRestTemplate rest;
    @Autowired UserRepository users;

    private static Map<String, String> body(String email) {
        return Map.of("name", "Asha", "email", email,
                "phone", "9876543210", "password", "s3cret-pass");
    }

    @Test
    void registerCreatesUserAndReturnsTokens() {
        ResponseEntity<Map> res = rest.postForEntity(
                "/api/auth/register", body("asha@avnagems.in"), Map.class);

        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(res.getBody().get("accessToken")).isNotNull();
        assertThat(res.getBody().get("refreshToken")).isNotNull();
        Map<String, Object> user = (Map<String, Object>) res.getBody().get("user");
        assertThat(user.get("email")).isEqualTo("asha@avnagems.in");
        assertThat(user.get("role")).isEqualTo("CUSTOMER");

        User saved = users.findByEmail("asha@avnagems.in").orElseThrow();
        assertThat(saved.getPasswordHash()).startsWith("$2"); // BCrypt, never plaintext
    }

    @Test
    void duplicateEmailReturns409() {
        rest.postForEntity("/api/auth/register", body("dup@avnagems.in"), Map.class);
        ResponseEntity<Map> res = rest.postForEntity(
                "/api/auth/register", body("dup@avnagems.in"), Map.class);
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(res.getBody().get("code")).isEqualTo("EMAIL_TAKEN");
    }

    @Test
    void invalidBodyReturns400() {
        ResponseEntity<Map> res = rest.postForEntity("/api/auth/register",
                Map.of("name", "", "email", "not-an-email", "phone", "12", "password", "x"),
                Map.class);
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(res.getBody().get("code")).isEqualTo("VALIDATION_ERROR");
    }

    @Test
    void malformedJsonBodyReturns400WithErrorShape() {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        HttpEntity<String> request = new HttpEntity<>("{ this is not valid json", headers);

        ResponseEntity<Map> res = rest.postForEntity("/api/auth/register", request, Map.class);

        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(res.getBody()).containsKey("code");
        assertThat(res.getBody().get("code")).isEqualTo("VALIDATION_ERROR");
    }
}
