package com.avnagems.api.auth;

import com.avnagems.api.AbstractIntegrationTest;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import static org.assertj.core.api.Assertions.assertThat;

class LoginIT extends AbstractIntegrationTest {

    @Autowired TestRestTemplate rest;

    private static final String EMAIL = "login-test@avnagems.in";
    private static final String PASSWORD = "s3cret-pass";

    @BeforeEach
    void ensureUser() {
        rest.postForEntity("/api/auth/register",
                Map.of("name", "Login Test", "email", EMAIL,
                       "phone", "9876543210", "password", PASSWORD), Map.class);
    }

    @Test
    void loginWithCorrectCredentialsReturnsTokens() {
        ResponseEntity<Map> res = rest.postForEntity("/api/auth/login",
                Map.of("email", EMAIL, "password", PASSWORD), Map.class);
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(res.getBody().get("accessToken")).isNotNull();
    }

    @Test
    void wrongPasswordReturns401() {
        ResponseEntity<Map> res = rest.postForEntity("/api/auth/login",
                Map.of("email", EMAIL, "password", "wrong-password"), Map.class);
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(res.getBody().get("code")).isEqualTo("BAD_CREDENTIALS");
    }

    @Test
    void unknownEmailReturnsSame401() {
        ResponseEntity<Map> res = rest.postForEntity("/api/auth/login",
                Map.of("email", "ghost@avnagems.in", "password", PASSWORD), Map.class);
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(res.getBody().get("code")).isEqualTo("BAD_CREDENTIALS");
    }

    @Test
    void refreshIssuesNewTokenPair() {
        Map login = rest.postForEntity("/api/auth/login",
                Map.of("email", EMAIL, "password", PASSWORD), Map.class).getBody();
        String refreshToken = (String) login.get("refreshToken");

        ResponseEntity<Map> res = rest.postForEntity("/api/auth/refresh",
                Map.of("refreshToken", refreshToken), Map.class);
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(res.getBody().get("accessToken")).isNotNull();
        assertThat(res.getBody().get("refreshToken")).isNotNull();
    }

    @Test
    void accessTokenRejectedAsRefreshToken() {
        Map login = rest.postForEntity("/api/auth/login",
                Map.of("email", EMAIL, "password", PASSWORD), Map.class).getBody();
        String accessToken = (String) login.get("accessToken");

        ResponseEntity<Map> res = rest.postForEntity("/api/auth/refresh",
                Map.of("refreshToken", accessToken), Map.class);
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(res.getBody().get("code")).isEqualTo("INVALID_TOKEN");
    }

    @Test
    void loginIsCaseInsensitiveOnEmail() {
        String mixedCaseEmail = "Mixed.Case@avnagems.in";
        rest.postForEntity("/api/auth/register",
                Map.of("name", "Mixed Case", "email", mixedCaseEmail,
                       "phone", "9876543210", "password", PASSWORD), Map.class);

        ResponseEntity<Map> res = rest.postForEntity("/api/auth/login",
                Map.of("email", "mixed.case@avnagems.in", "password", PASSWORD), Map.class);
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(res.getBody().get("accessToken")).isNotNull();
    }

    @Test
    void registeringSameEmailWithDifferentCasingReturns409() {
        String email = "Case.Dup@avnagems.in";
        rest.postForEntity("/api/auth/register",
                Map.of("name", "Case Dup", "email", email,
                       "phone", "9876543210", "password", PASSWORD), Map.class);

        ResponseEntity<Map> res = rest.postForEntity("/api/auth/register",
                Map.of("name", "Case Dup", "email", "case.dup@avnagems.in",
                       "phone", "9876543210", "password", PASSWORD), Map.class);
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(res.getBody().get("code")).isEqualTo("EMAIL_TAKEN");
    }
}
