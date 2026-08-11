package com.avnagems.api.auth;

import io.jsonwebtoken.JwtException;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtServiceTest {

    private static final String SECRET =
            "dGVzdC1zZWNyZXQtdGVzdC1zZWNyZXQtdGVzdC1zZWNyZXQtdGVzdC1zZWNyZXQ=";

    private final JwtService jwt = new JwtService(SECRET, 15, 7);

    @Test
    void accessTokenRoundTrips() {
        String token = jwt.issueAccessToken(42L, "c@avnagems.in", Role.CUSTOMER);
        JwtService.TokenClaims claims = jwt.parse(token);
        assertThat(claims.userId()).isEqualTo(42L);
        assertThat(claims.email()).isEqualTo("c@avnagems.in");
        assertThat(claims.role()).isEqualTo(Role.CUSTOMER);
        assertThat(claims.type()).isEqualTo("access");
    }

    @Test
    void refreshTokenRoundTrips() {
        String token = jwt.issueRefreshToken(42L);
        JwtService.TokenClaims claims = jwt.parse(token);
        assertThat(claims.userId()).isEqualTo(42L);
        assertThat(claims.type()).isEqualTo("refresh");
    }

    @Test
    void tamperedTokenRejected() {
        String token = jwt.issueAccessToken(42L, "c@avnagems.in", Role.CUSTOMER);
        String tampered = token.substring(0, token.length() - 4) + "AAAA";
        assertThatThrownBy(() -> jwt.parse(tampered)).isInstanceOf(JwtException.class);
    }

    @Test
    void tokenSignedWithDifferentSecretRejected() {
        JwtService other = new JwtService(
                "b3RoZXItc2VjcmV0LW90aGVyLXNlY3JldC1vdGhlci1zZWNyZXQtb3RoZXItc2Vj", 15, 7);
        String token = other.issueAccessToken(42L, "c@avnagems.in", Role.CUSTOMER);
        assertThatThrownBy(() -> jwt.parse(token)).isInstanceOf(JwtException.class);
    }
}
