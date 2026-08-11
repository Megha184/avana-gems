package com.avnagems.api;

import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Testcontainers
public abstract class AbstractIntegrationTest {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer<?> POSTGRES =
            new PostgreSQLContainer<>("postgres:16-alpine");

    @DynamicPropertySource
    static void jwtSecret(DynamicPropertyRegistry registry) {
        // 47-byte (376-bit) test-only secret; HS256 needs >= 256 bits
        registry.add("avna.jwt.secret",
                () -> "dGVzdC1zZWNyZXQtdGVzdC1zZWNyZXQtdGVzdC1zZWNyZXQtdGVzdC1zZWNyZXQ=");
    }

    @DynamicPropertySource
    static void razorpaySecrets(DynamicPropertyRegistry registry) {
        // Dummy test-only values; RazorpayProperties fails startup when these are blank.
        registry.add("avna.payment.key-id", () -> "rzp_test_dummykeyid");
        registry.add("avna.payment.key-secret", () -> "test-key-secret");
        registry.add("avna.payment.webhook-secret", () -> "test-webhook-secret");
    }
}
