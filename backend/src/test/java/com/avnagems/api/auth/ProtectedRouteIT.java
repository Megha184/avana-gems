package com.avnagems.api.auth;

import com.avnagems.api.AbstractIntegrationTest;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.*;

import static org.assertj.core.api.Assertions.assertThat;

class ProtectedRouteIT extends AbstractIntegrationTest {

    @Autowired TestRestTemplate rest;

    private Map register(String email) {
        return rest.postForEntity("/api/auth/register",
                Map.of("name", "P Test", "email", email,
                       "phone", "9876543210", "password", "s3cret-pass"),
                Map.class).getBody();
    }

    private ResponseEntity<Map> getWithToken(String path, String token) {
        HttpHeaders headers = new HttpHeaders();
        if (token != null) headers.setBearerAuth(token);
        return rest.exchange(path, HttpMethod.GET, new HttpEntity<>(headers), Map.class);
    }

    @Test
    void meReturnsCurrentUser() {
        Map auth = register("me-test@avnagems.in");
        ResponseEntity<Map> res = getWithToken("/api/auth/me", (String) auth.get("accessToken"));
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(res.getBody().get("email")).isEqualTo("me-test@avnagems.in");
        assertThat(res.getBody().get("role")).isEqualTo("CUSTOMER");
    }

    @Test
    void meWithoutTokenReturns401() {
        assertThat(getWithToken("/api/auth/me", null).getStatusCode())
                .isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void refreshTokenRejectedForApiAccess() {
        Map auth = register("refresh-as-access@avnagems.in");
        ResponseEntity<Map> res = getWithToken("/api/auth/me", (String) auth.get("refreshToken"));
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void adminRouteForbiddenForCustomer() {
        Map auth = register("customer-admin-test@avnagems.in");
        ResponseEntity<Map> res = getWithToken("/api/admin/ping", (String) auth.get("accessToken"));
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
    }
}
