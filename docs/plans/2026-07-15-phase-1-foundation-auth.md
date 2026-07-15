# Avna Gems Phase 1: Foundation + Auth Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Working Spring Boot + React skeleton with PostgreSQL, Flyway, and complete register/login/refresh JWT auth with CUSTOMER/ADMIN roles.

**Architecture:** Spring Boot 3 monolith (`com.avnagems.api`) with package-per-module (`auth`, `common`, `config`); React (Vite + TypeScript) SPA calling `/api/**`. JWT is stateless: short-lived access token + longer refresh token, both HS256. Integration tests run against real PostgreSQL via Testcontainers.

**Tech Stack:** Java 21, Spring Boot 3.4.x (web, data-jpa, security, validation, flyway), PostgreSQL 16, jjwt 0.12, Testcontainers, React 18 + Vite + TypeScript, react-router.

## Global Constraints

- Java 17 (temporary — spec targets 21; downgraded because only JDK 17 is installed locally, all plan code is 17-compatible); Spring Boot 3.4.x; Maven.
- Base package `com.avnagems.api`. All REST endpoints under `/api/`.
- PostgreSQL only (no H2 — tests use Testcontainers `postgres:16-alpine`).
- All schema changes via Flyway migrations in `src/main/resources/db/migration/`.
- Error responses always `{"code": "...", "message": "..."}` (spec §9).
- Passwords: BCrypt. Roles: `CUSTOMER`, `ADMIN` (spec §3).
- JWT secret from env var `AVNA_JWT_SECRET`; never committed. Access token TTL 15 min, refresh 7 days.
- Currency/market context: INR-only (no i18n scaffolding).
- Frontend: TypeScript, Vite, react-router; API base path `/api` (Vite dev proxy to `:8080`).
- Commit after every green test cycle. Commit messages end with `Co-Authored-By: Claude Opus 4.8 <noreply@anthropic.com>`.

**Repo layout produced by this plan:**

```
avna-gems/
├── backend/                 # Spring Boot
│   ├── pom.xml
│   └── src/main/java/com/avnagems/api/{AvnaGemsApplication,common,config,auth}
└── frontend/                # Vite React TS
    └── src/{api,auth,pages}
```

---

### Task 1: Spring Boot skeleton + health endpoint

**Files:**
- Create: `backend/pom.xml`
- Create: `backend/src/main/java/com/avnagems/api/AvnaGemsApplication.java`
- Create: `backend/src/main/java/com/avnagems/api/common/HealthController.java`
- Create: `backend/src/main/resources/application.yml`
- Test: `backend/src/test/java/com/avnagems/api/common/HealthControllerTest.java`

**Interfaces:**
- Consumes: nothing (first task).
- Produces: running app on `:8080`; `GET /api/health` → `200 {"status":"UP"}`; Maven build all later tasks extend.

- [ ] **Step 1: Create `backend/pom.xml`**

```xml
<?xml version="1.0" encoding="UTF-8"?>
<project xmlns="http://maven.apache.org/POM/4.0.0"
         xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
         xsi:schemaLocation="http://maven.apache.org/POM/4.0.0 https://maven.apache.org/xsd/maven-4.0.0.xsd">
  <modelVersion>4.0.0</modelVersion>
  <parent>
    <groupId>org.springframework.boot</groupId>
    <artifactId>spring-boot-starter-parent</artifactId>
    <version>3.4.1</version>
    <relativePath/>
  </parent>
  <groupId>com.avnagems</groupId>
  <artifactId>avna-gems-api</artifactId>
  <version>0.1.0-SNAPSHOT</version>
  <properties>
    <java.version>17</java.version>
    <jjwt.version>0.12.6</jjwt.version>
  </properties>
  <dependencies>
    <dependency><groupId>org.springframework.boot</groupId><artifactId>spring-boot-starter-web</artifactId></dependency>
    <dependency><groupId>org.springframework.boot</groupId><artifactId>spring-boot-starter-data-jpa</artifactId></dependency>
    <dependency><groupId>org.springframework.boot</groupId><artifactId>spring-boot-starter-security</artifactId></dependency>
    <dependency><groupId>org.springframework.boot</groupId><artifactId>spring-boot-starter-validation</artifactId></dependency>
    <dependency><groupId>org.flywaydb</groupId><artifactId>flyway-core</artifactId></dependency>
    <dependency><groupId>org.flywaydb</groupId><artifactId>flyway-database-postgresql</artifactId></dependency>
    <dependency><groupId>org.postgresql</groupId><artifactId>postgresql</artifactId><scope>runtime</scope></dependency>
    <dependency><groupId>io.jsonwebtoken</groupId><artifactId>jjwt-api</artifactId><version>${jjwt.version}</version></dependency>
    <dependency><groupId>io.jsonwebtoken</groupId><artifactId>jjwt-impl</artifactId><version>${jjwt.version}</version><scope>runtime</scope></dependency>
    <dependency><groupId>io.jsonwebtoken</groupId><artifactId>jjwt-jackson</artifactId><version>${jjwt.version}</version><scope>runtime</scope></dependency>
    <dependency><groupId>org.springframework.boot</groupId><artifactId>spring-boot-starter-test</artifactId><scope>test</scope></dependency>
    <dependency><groupId>org.springframework.security</groupId><artifactId>spring-security-test</artifactId><scope>test</scope></dependency>
    <dependency><groupId>org.springframework.boot</groupId><artifactId>spring-boot-testcontainers</artifactId><scope>test</scope></dependency>
    <dependency><groupId>org.testcontainers</groupId><artifactId>postgresql</artifactId><scope>test</scope></dependency>
    <dependency><groupId>org.testcontainers</groupId><artifactId>junit-jupiter</artifactId><scope>test</scope></dependency>
  </dependencies>
  <build>
    <plugins>
      <plugin><groupId>org.springframework.boot</groupId><artifactId>spring-boot-maven-plugin</artifactId></plugin>
    </plugins>
  </build>
</project>
```

- [ ] **Step 2: Create main class and `application.yml`**

`backend/src/main/java/com/avnagems/api/AvnaGemsApplication.java`:

```java
package com.avnagems.api;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
public class AvnaGemsApplication {
    public static void main(String[] args) {
        SpringApplication.run(AvnaGemsApplication.class, args);
    }
}
```

`backend/src/main/resources/application.yml`:

```yaml
spring:
  application:
    name: avna-gems-api
  datasource:
    url: ${AVNA_DB_URL:jdbc:postgresql://localhost:5432/avnagems}
    username: ${AVNA_DB_USER:avnagems}
    password: ${AVNA_DB_PASSWORD:avnagems}
  jpa:
    hibernate:
      ddl-auto: validate
    open-in-view: false
avna:
  jwt:
    secret: ${AVNA_JWT_SECRET:}
    access-ttl-minutes: 15
    refresh-ttl-days: 7
```

- [ ] **Step 3: Write the failing test**

`backend/src/test/java/com/avnagems/api/common/HealthControllerTest.java`:

```java
package com.avnagems.api.common;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(HealthController.class)
class HealthControllerTest {

    @Autowired MockMvc mvc;

    @Test
    void healthReturnsUp() throws Exception {
        mvc.perform(get("/api/health").with(SecurityMockMvcRequestPostProcessors.anonymous()))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.status").value("UP"));
    }
}
```

- [ ] **Step 4: Run test to verify it fails**

Run: `cd backend && ./mvnw test -Dtest=HealthControllerTest` (generate wrapper first: `mvn wrapper:wrapper`)
Expected: FAIL — `HealthController` does not exist (compilation error).

Note: `@WebMvcTest` pulls in Spring Security's default config, which permits nothing; until Task 7 adds `SecurityConfig`, the default `@WebMvcTest` security allows the request with `anonymous()` only if we disable CSRF-protected methods — GET is safe, so this passes. If a 401 occurs instead, annotate the test class with `@AutoConfigureMockMvc(addFilters = false)` and drop the `anonymous()` post-processor.

- [ ] **Step 5: Implement `HealthController`**

`backend/src/main/java/com/avnagems/api/common/HealthController.java`:

```java
package com.avnagems.api.common;

import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/health")
public class HealthController {

    @GetMapping
    public Map<String, String> health() {
        return Map.of("status", "UP");
    }
}
```

- [ ] **Step 6: Run test to verify it passes**

Run: `cd backend && ./mvnw test -Dtest=HealthControllerTest`
Expected: PASS (1 test, 0 failures).

- [ ] **Step 7: Commit**

```bash
git add backend
git commit -m "feat: Spring Boot skeleton with health endpoint

Co-Authored-By: Claude Opus 4.8 <noreply@anthropic.com>"
```

---

### Task 2: Testcontainers base + users migration

**Files:**
- Create: `backend/src/test/java/com/avnagems/api/AbstractIntegrationTest.java`
- Create: `backend/src/main/resources/db/migration/V1__create_users.sql`
- Test: `backend/src/test/java/com/avnagems/api/MigrationIT.java`

**Interfaces:**
- Consumes: Task 1 build.
- Produces: `AbstractIntegrationTest` (extend for any DB-backed integration test — starts `postgres:16-alpine`, runs Flyway, sets test JWT secret); `users` table.

- [ ] **Step 1: Create the shared integration-test base**

`backend/src/test/java/com/avnagems/api/AbstractIntegrationTest.java`:

```java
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
        // 64-byte base64 test-only secret (HS256 requires >= 256 bits)
        registry.add("avna.jwt.secret",
                () -> "dGVzdC1zZWNyZXQtdGVzdC1zZWNyZXQtdGVzdC1zZWNyZXQtdGVzdC1zZWNyZXQ=");
    }
}
```

- [ ] **Step 2: Write the failing migration test**

`backend/src/test/java/com/avnagems/api/MigrationIT.java`:

```java
package com.avnagems.api;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.assertj.core.api.Assertions.assertThat;

class MigrationIT extends AbstractIntegrationTest {

    @Autowired JdbcTemplate jdbc;

    @Test
    void usersTableExistsWithExpectedColumns() {
        Integer count = jdbc.queryForObject("""
            SELECT count(*) FROM information_schema.columns
            WHERE table_name = 'users'
              AND column_name IN ('id','name','email','phone','password_hash','role','created_at')
            """, Integer.class);
        assertThat(count).isEqualTo(7);
    }
}
```

- [ ] **Step 3: Run test to verify it fails**

Run: `cd backend && ./mvnw test -Dtest=MigrationIT` (requires Docker running)
Expected: FAIL — count is 0 (no migration yet; Flyway finds no scripts and the query returns 0).

- [ ] **Step 4: Write the migration**

`backend/src/main/resources/db/migration/V1__create_users.sql`:

```sql
CREATE TABLE users (
    id            BIGSERIAL PRIMARY KEY,
    name          VARCHAR(120)  NOT NULL,
    email         VARCHAR(255)  NOT NULL UNIQUE,
    phone         VARCHAR(15)   NOT NULL,
    password_hash VARCHAR(100)  NOT NULL,
    role          VARCHAR(20)   NOT NULL DEFAULT 'CUSTOMER',
    created_at    TIMESTAMPTZ   NOT NULL DEFAULT now(),
    CONSTRAINT users_role_check CHECK (role IN ('CUSTOMER', 'ADMIN'))
);

CREATE INDEX idx_users_email ON users (email);
```

- [ ] **Step 5: Run test to verify it passes**

Run: `cd backend && ./mvnw test -Dtest=MigrationIT`
Expected: PASS.

- [ ] **Step 6: Commit**

```bash
git add backend/src
git commit -m "feat: Testcontainers base and users table migration

Co-Authored-By: Claude Opus 4.8 <noreply@anthropic.com>"
```

---

### Task 3: User entity, Role enum, repository

**Files:**
- Create: `backend/src/main/java/com/avnagems/api/auth/Role.java`
- Create: `backend/src/main/java/com/avnagems/api/auth/User.java`
- Create: `backend/src/main/java/com/avnagems/api/auth/UserRepository.java`
- Test: `backend/src/test/java/com/avnagems/api/auth/UserRepositoryIT.java`

**Interfaces:**
- Consumes: `users` table (Task 2), `AbstractIntegrationTest` (Task 2).
- Produces: `enum Role { CUSTOMER, ADMIN }`; entity `User` (fields `Long id`, `String name`, `String email`, `String phone`, `String passwordHash`, `Role role`, `Instant createdAt`; getters/setters for all); `UserRepository extends JpaRepository<User, Long>` with `Optional<User> findByEmail(String email)` and `boolean existsByEmail(String email)`.

- [ ] **Step 1: Write the failing repository test**

`backend/src/test/java/com/avnagems/api/auth/UserRepositoryIT.java`:

```java
package com.avnagems.api.auth;

import com.avnagems.api.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import static org.assertj.core.api.Assertions.assertThat;

class UserRepositoryIT extends AbstractIntegrationTest {

    @Autowired UserRepository users;

    @Test
    void savesAndFindsByEmail() {
        User u = new User();
        u.setName("Test Customer");
        u.setEmail("repo-test@avnagems.in");
        u.setPhone("9999999999");
        u.setPasswordHash("$2a$10$abcdefghijklmnopqrstuv");
        u.setRole(Role.CUSTOMER);
        users.save(u);

        assertThat(users.findByEmail("repo-test@avnagems.in"))
                .isPresent()
                .get()
                .satisfies(found -> {
                    assertThat(found.getId()).isNotNull();
                    assertThat(found.getRole()).isEqualTo(Role.CUSTOMER);
                    assertThat(found.getCreatedAt()).isNotNull();
                });
        assertThat(users.existsByEmail("repo-test@avnagems.in")).isTrue();
        assertThat(users.existsByEmail("nobody@avnagems.in")).isFalse();
    }
}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `cd backend && ./mvnw test -Dtest=UserRepositoryIT`
Expected: FAIL — compilation error (`User`, `Role`, `UserRepository` missing).

- [ ] **Step 3: Implement entity, enum, repository**

`backend/src/main/java/com/avnagems/api/auth/Role.java`:

```java
package com.avnagems.api.auth;

public enum Role {
    CUSTOMER, ADMIN
}
```

`backend/src/main/java/com/avnagems/api/auth/User.java`:

```java
package com.avnagems.api.auth;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "users")
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String name;

    @Column(nullable = false, unique = true)
    private String email;

    @Column(nullable = false)
    private String phone;

    @Column(name = "password_hash", nullable = false)
    private String passwordHash;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Role role = Role.CUSTOMER;

    @Column(name = "created_at", nullable = false, updatable = false, insertable = false)
    private Instant createdAt;

    public Long getId() { return id; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }
    public String getPhone() { return phone; }
    public void setPhone(String phone) { this.phone = phone; }
    public String getPasswordHash() { return passwordHash; }
    public void setPasswordHash(String passwordHash) { this.passwordHash = passwordHash; }
    public Role getRole() { return role; }
    public void setRole(Role role) { this.role = role; }
    public Instant getCreatedAt() { return createdAt; }
}
```

Note: `createdAt` is DB-generated (`DEFAULT now()`, `insertable = false`), so a fresh save then re-read has it populated. The test re-reads via `findByEmail`.

`backend/src/main/java/com/avnagems/api/auth/UserRepository.java`:

```java
package com.avnagems.api.auth;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UserRepository extends JpaRepository<User, Long> {
    Optional<User> findByEmail(String email);
    boolean existsByEmail(String email);
}
```

- [ ] **Step 4: Run test to verify it passes**

Run: `cd backend && ./mvnw test -Dtest=UserRepositoryIT`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add backend/src
git commit -m "feat: User entity, Role enum, UserRepository

Co-Authored-By: Claude Opus 4.8 <noreply@anthropic.com>"
```

---

### Task 4: JwtService

**Files:**
- Create: `backend/src/main/java/com/avnagems/api/auth/JwtService.java`
- Test: `backend/src/test/java/com/avnagems/api/auth/JwtServiceTest.java`

**Interfaces:**
- Consumes: `Role` (Task 3).
- Produces: `JwtService` bean with:
  - `String issueAccessToken(Long userId, String email, Role role)` — 15-min TTL, claims `email`, `role`, `typ=access`, subject = userId.
  - `String issueRefreshToken(Long userId)` — 7-day TTL, claim `typ=refresh`.
  - `TokenClaims parse(String token)` — throws `io.jsonwebtoken.JwtException` on invalid/expired.
  - `record TokenClaims(Long userId, String email, Role role, String type)` (email/role null on refresh tokens).

- [ ] **Step 1: Write the failing unit test**

`backend/src/test/java/com/avnagems/api/auth/JwtServiceTest.java`:

```java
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
```

- [ ] **Step 2: Run test to verify it fails**

Run: `cd backend && ./mvnw test -Dtest=JwtServiceTest`
Expected: FAIL — compilation error (`JwtService` missing).

- [ ] **Step 3: Implement `JwtService`**

`backend/src/main/java/com/avnagems/api/auth/JwtService.java`:

```java
package com.avnagems.api.auth;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import javax.crypto.SecretKey;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class JwtService {

    private static final String CLAIM_EMAIL = "email";
    private static final String CLAIM_ROLE = "role";
    private static final String CLAIM_TYPE = "typ";
    private static final String TYPE_ACCESS = "access";
    private static final String TYPE_REFRESH = "refresh";

    private final SecretKey key;
    private final Duration accessTtl;
    private final Duration refreshTtl;

    public JwtService(
            @Value("${avna.jwt.secret}") String base64Secret,
            @Value("${avna.jwt.access-ttl-minutes}") long accessTtlMinutes,
            @Value("${avna.jwt.refresh-ttl-days}") long refreshTtlDays) {
        this.key = Keys.hmacShaKeyFor(Base64.getDecoder().decode(base64Secret));
        this.accessTtl = Duration.ofMinutes(accessTtlMinutes);
        this.refreshTtl = Duration.ofDays(refreshTtlDays);
    }

    public String issueAccessToken(Long userId, String email, Role role) {
        return Jwts.builder()
                .subject(String.valueOf(userId))
                .claim(CLAIM_EMAIL, email)
                .claim(CLAIM_ROLE, role.name())
                .claim(CLAIM_TYPE, TYPE_ACCESS)
                .issuedAt(new Date())
                .expiration(Date.from(Instant.now().plus(accessTtl)))
                .signWith(key)
                .compact();
    }

    public String issueRefreshToken(Long userId) {
        return Jwts.builder()
                .subject(String.valueOf(userId))
                .claim(CLAIM_TYPE, TYPE_REFRESH)
                .issuedAt(new Date())
                .expiration(Date.from(Instant.now().plus(refreshTtl)))
                .signWith(key)
                .compact();
    }

    /** @throws io.jsonwebtoken.JwtException on invalid signature or expired token */
    public TokenClaims parse(String token) {
        Claims claims = Jwts.parser().verifyWith(key).build()
                .parseSignedClaims(token).getPayload();
        String roleName = claims.get(CLAIM_ROLE, String.class);
        return new TokenClaims(
                Long.valueOf(claims.getSubject()),
                claims.get(CLAIM_EMAIL, String.class),
                roleName == null ? null : Role.valueOf(roleName),
                claims.get(CLAIM_TYPE, String.class));
    }

    public record TokenClaims(Long userId, String email, Role role, String type) {}
}
```

- [ ] **Step 4: Run test to verify it passes**

Run: `cd backend && ./mvnw test -Dtest=JwtServiceTest`
Expected: PASS (4 tests).

- [ ] **Step 5: Commit**

```bash
git add backend/src
git commit -m "feat: JwtService with access/refresh tokens

Co-Authored-By: Claude Opus 4.8 <noreply@anthropic.com>"
```

---

### Task 5: Error handling + registration endpoint

**Files:**
- Create: `backend/src/main/java/com/avnagems/api/common/ApiError.java`
- Create: `backend/src/main/java/com/avnagems/api/common/ApiException.java`
- Create: `backend/src/main/java/com/avnagems/api/common/GlobalExceptionHandler.java`
- Create: `backend/src/main/java/com/avnagems/api/auth/dto/RegisterRequest.java`
- Create: `backend/src/main/java/com/avnagems/api/auth/dto/AuthResponse.java`
- Create: `backend/src/main/java/com/avnagems/api/auth/AuthService.java`
- Create: `backend/src/main/java/com/avnagems/api/auth/AuthController.java`
- Create: `backend/src/main/java/com/avnagems/api/config/PasswordConfig.java`
- Test: `backend/src/test/java/com/avnagems/api/auth/RegisterIT.java`

**Interfaces:**
- Consumes: `User`, `Role`, `UserRepository` (Task 3), `JwtService` (Task 4).
- Produces:
  - `POST /api/auth/register` body `{name, email, phone, password}` → `201 {accessToken, refreshToken, user: {id, name, email, role}}`; `409 {code:"EMAIL_TAKEN"}` on duplicate; `400 {code:"VALIDATION_ERROR"}` on bad input.
  - `record AuthResponse(String accessToken, String refreshToken, UserSummary user)` with nested `record UserSummary(Long id, String name, String email, Role role)`.
  - `AuthService.register(RegisterRequest req) : AuthResponse`.
  - `ApiException(HttpStatus status, String code, String message)` and `record ApiError(String code, String message)` — used by every later module.
  - `PasswordEncoder` bean (BCrypt).

- [ ] **Step 1: Write the failing integration test**

`backend/src/test/java/com/avnagems/api/auth/RegisterIT.java`:

```java
package com.avnagems.api.auth;

import com.avnagems.api.AbstractIntegrationTest;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpStatus;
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
}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `cd backend && ./mvnw test -Dtest=RegisterIT`
Expected: FAIL — 401/403 (no permitted route, no controller). With default Spring Security config all requests are rejected; that's fine — the test expects 201/409/400 and fails.

- [ ] **Step 3: Implement error types, DTOs, service, controller, password config**

`backend/src/main/java/com/avnagems/api/common/ApiError.java`:

```java
package com.avnagems.api.common;

public record ApiError(String code, String message) {}
```

`backend/src/main/java/com/avnagems/api/common/ApiException.java`:

```java
package com.avnagems.api.common;

import org.springframework.http.HttpStatus;

public class ApiException extends RuntimeException {
    private final HttpStatus status;
    private final String code;

    public ApiException(HttpStatus status, String code, String message) {
        super(message);
        this.status = status;
        this.code = code;
    }

    public HttpStatus getStatus() { return status; }
    public String getCode() { return code; }
}
```

`backend/src/main/java/com/avnagems/api/common/GlobalExceptionHandler.java`:

```java
package com.avnagems.api.common;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(ApiException.class)
    public ResponseEntity<ApiError> handleApi(ApiException ex) {
        return ResponseEntity.status(ex.getStatus())
                .body(new ApiError(ex.getCode(), ex.getMessage()));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiError> handleValidation(MethodArgumentNotValidException ex) {
        String detail = ex.getBindingResult().getFieldErrors().stream()
                .map(f -> f.getField() + ": " + f.getDefaultMessage())
                .findFirst().orElse("invalid request");
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(new ApiError("VALIDATION_ERROR", detail));
    }
}
```

`backend/src/main/java/com/avnagems/api/auth/dto/RegisterRequest.java`:

```java
package com.avnagems.api.auth.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record RegisterRequest(
        @NotBlank @Size(max = 120) String name,
        @NotBlank @Email @Size(max = 255) String email,
        @NotBlank @Pattern(regexp = "\\d{10}", message = "must be a 10-digit phone number") String phone,
        @NotBlank @Size(min = 8, max = 72) String password) {}
```

`backend/src/main/java/com/avnagems/api/auth/dto/AuthResponse.java`:

```java
package com.avnagems.api.auth.dto;

import com.avnagems.api.auth.Role;

public record AuthResponse(String accessToken, String refreshToken, UserSummary user) {
    public record UserSummary(Long id, String name, String email, Role role) {}
}
```

`backend/src/main/java/com/avnagems/api/config/PasswordConfig.java`:

```java
package com.avnagems.api.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

@Configuration
public class PasswordConfig {

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}
```

`backend/src/main/java/com/avnagems/api/auth/AuthService.java`:

```java
package com.avnagems.api.auth;

import com.avnagems.api.auth.dto.AuthResponse;
import com.avnagems.api.auth.dto.RegisterRequest;
import com.avnagems.api.common.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

    private static final String CODE_EMAIL_TAKEN = "EMAIL_TAKEN";

    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwt;

    public AuthService(UserRepository users, PasswordEncoder passwordEncoder, JwtService jwt) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.jwt = jwt;
    }

    @Transactional
    public AuthResponse register(RegisterRequest req) {
        if (users.existsByEmail(req.email())) {
            throw new ApiException(HttpStatus.CONFLICT, CODE_EMAIL_TAKEN,
                    "An account with this email already exists");
        }
        User user = new User();
        user.setName(req.name());
        user.setEmail(req.email());
        user.setPhone(req.phone());
        user.setPasswordHash(passwordEncoder.encode(req.password()));
        user.setRole(Role.CUSTOMER);
        users.save(user);
        return toAuthResponse(user);
    }

    AuthResponse toAuthResponse(User user) {
        return new AuthResponse(
                jwt.issueAccessToken(user.getId(), user.getEmail(), user.getRole()),
                jwt.issueRefreshToken(user.getId()),
                new AuthResponse.UserSummary(
                        user.getId(), user.getName(), user.getEmail(), user.getRole()));
    }
}
```

`backend/src/main/java/com/avnagems/api/auth/AuthController.java`:

```java
package com.avnagems.api.auth;

import com.avnagems.api.auth.dto.AuthResponse;
import com.avnagems.api.auth.dto.RegisterRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService auth;

    public AuthController(AuthService auth) {
        this.auth = auth;
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public AuthResponse register(@Valid @RequestBody RegisterRequest req) {
        return auth.register(req);
    }
}
```

Also add a minimal temporary security opening so `/api/auth/**` and `/api/health` are reachable (fully replaced in Task 7) — `backend/src/main/java/com/avnagems/api/config/SecurityConfig.java`:

```java
package com.avnagems.api.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
@EnableWebSecurity
public class SecurityConfig {

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        return http
                .csrf(csrf -> csrf.disable())
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(reqs -> reqs
                        .requestMatchers("/api/auth/**", "/api/health").permitAll()
                        .anyRequest().authenticated())
                .build();
    }
}
```

- [ ] **Step 4: Run test to verify it passes**

Run: `cd backend && ./mvnw test -Dtest=RegisterIT`
Expected: PASS (3 tests).

- [ ] **Step 5: Run the whole suite and commit**

Run: `cd backend && ./mvnw test`
Expected: all tests pass.

```bash
git add backend/src
git commit -m "feat: registration endpoint with global error handling

Co-Authored-By: Claude Opus 4.8 <noreply@anthropic.com>"
```

---

### Task 6: Login + refresh endpoints

**Files:**
- Create: `backend/src/main/java/com/avnagems/api/auth/dto/LoginRequest.java`
- Create: `backend/src/main/java/com/avnagems/api/auth/dto/RefreshRequest.java`
- Modify: `backend/src/main/java/com/avnagems/api/auth/AuthService.java` (add `login`, `refresh`)
- Modify: `backend/src/main/java/com/avnagems/api/auth/AuthController.java` (add endpoints)
- Test: `backend/src/test/java/com/avnagems/api/auth/LoginIT.java`

**Interfaces:**
- Consumes: `AuthService.toAuthResponse(User)` (Task 5), `JwtService.parse` (Task 4), `UserRepository.findByEmail` (Task 3).
- Produces:
  - `POST /api/auth/login` body `{email, password}` → `200 AuthResponse`; `401 {code:"BAD_CREDENTIALS"}` for wrong email OR wrong password (same code — don't leak which).
  - `POST /api/auth/refresh` body `{refreshToken}` → `200 AuthResponse` (new pair); `401 {code:"INVALID_TOKEN"}` for garbage/expired/access-token-passed-as-refresh.
  - `AuthService.login(LoginRequest) : AuthResponse`, `AuthService.refresh(String refreshToken) : AuthResponse`.

- [ ] **Step 1: Write the failing test**

`backend/src/test/java/com/avnagems/api/auth/LoginIT.java`:

```java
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
}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `cd backend && ./mvnw test -Dtest=LoginIT`
Expected: FAIL — 404/401 on `/api/auth/login` (endpoint missing).

- [ ] **Step 3: Implement DTOs and service/controller additions**

`backend/src/main/java/com/avnagems/api/auth/dto/LoginRequest.java`:

```java
package com.avnagems.api.auth.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

public record LoginRequest(@NotBlank @Email String email, @NotBlank String password) {}
```

`backend/src/main/java/com/avnagems/api/auth/dto/RefreshRequest.java`:

```java
package com.avnagems.api.auth.dto;

import jakarta.validation.constraints.NotBlank;

public record RefreshRequest(@NotBlank String refreshToken) {}
```

Add to `AuthService` (below `register`):

```java
    private static final String CODE_BAD_CREDENTIALS = "BAD_CREDENTIALS";
    private static final String CODE_INVALID_TOKEN = "INVALID_TOKEN";
    private static final String TYPE_REFRESH = "refresh";

    public AuthResponse login(com.avnagems.api.auth.dto.LoginRequest req) {
        User user = users.findByEmail(req.email())
                .filter(u -> passwordEncoder.matches(req.password(), u.getPasswordHash()))
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED,
                        CODE_BAD_CREDENTIALS, "Invalid email or password"));
        return toAuthResponse(user);
    }

    public AuthResponse refresh(String refreshToken) {
        JwtService.TokenClaims claims;
        try {
            claims = jwt.parse(refreshToken);
        } catch (io.jsonwebtoken.JwtException | IllegalArgumentException e) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, CODE_INVALID_TOKEN,
                    "Invalid or expired refresh token");
        }
        if (!TYPE_REFRESH.equals(claims.type())) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, CODE_INVALID_TOKEN,
                    "Invalid or expired refresh token");
        }
        User user = users.findById(claims.userId())
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED,
                        CODE_INVALID_TOKEN, "Invalid or expired refresh token"));
        return toAuthResponse(user);
    }
```

Add to `AuthController`:

```java
    @PostMapping("/login")
    public AuthResponse login(@Valid @RequestBody com.avnagems.api.auth.dto.LoginRequest req) {
        return auth.login(req);
    }

    @PostMapping("/refresh")
    public AuthResponse refresh(@Valid @RequestBody com.avnagems.api.auth.dto.RefreshRequest req) {
        return auth.refresh(req.refreshToken());
    }
```

(Use plain imports rather than fully-qualified names — shown qualified here only for unambiguity.)

- [ ] **Step 4: Run test to verify it passes**

Run: `cd backend && ./mvnw test -Dtest=LoginIT`
Expected: PASS (5 tests).

- [ ] **Step 5: Commit**

```bash
git add backend/src
git commit -m "feat: login and token refresh endpoints

Co-Authored-By: Claude Opus 4.8 <noreply@anthropic.com>"
```

---

### Task 7: JWT auth filter, protected routes, /api/auth/me

**Files:**
- Create: `backend/src/main/java/com/avnagems/api/config/JwtAuthFilter.java`
- Modify: `backend/src/main/java/com/avnagems/api/config/SecurityConfig.java`
- Modify: `backend/src/main/java/com/avnagems/api/auth/AuthController.java` (add `/me`)
- Test: `backend/src/test/java/com/avnagems/api/auth/ProtectedRouteIT.java`

**Interfaces:**
- Consumes: `JwtService.parse` (Task 4), `Role` (Task 3), `AuthResponse.UserSummary` (Task 5).
- Produces:
  - Requests with header `Authorization: Bearer <accessToken>` are authenticated; principal name = userId string; authority `ROLE_CUSTOMER`/`ROLE_ADMIN`.
  - `GET /api/auth/me` → `200 UserSummary` when authenticated, `401` otherwise.
  - `/api/admin/**` requires `ROLE_ADMIN` (403 for customers) — the rule later phases rely on.
  - Refresh tokens are NOT accepted for API access (typ check in filter).

- [ ] **Step 1: Write the failing test**

`backend/src/test/java/com/avnagems/api/auth/ProtectedRouteIT.java`:

```java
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
```

- [ ] **Step 2: Run test to verify it fails**

Run: `cd backend && ./mvnw test -Dtest=ProtectedRouteIT`
Expected: FAIL — `/api/auth/me` currently 404 (it's under permitted `/api/auth/**` but no handler), and no JWT filter exists so authenticated cases can't pass.

- [ ] **Step 3: Implement filter, final security config, `/me`**

`backend/src/main/java/com/avnagems/api/config/JwtAuthFilter.java`:

```java
package com.avnagems.api.config;

import com.avnagems.api.auth.JwtService;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
public class JwtAuthFilter extends OncePerRequestFilter {

    private static final String BEARER_PREFIX = "Bearer ";
    private static final String TYPE_ACCESS = "access";

    private final JwtService jwt;

    public JwtAuthFilter(JwtService jwt) {
        this.jwt = jwt;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {
        String header = request.getHeader("Authorization");
        if (header != null && header.startsWith(BEARER_PREFIX)) {
            try {
                JwtService.TokenClaims claims = jwt.parse(header.substring(BEARER_PREFIX.length()));
                if (TYPE_ACCESS.equals(claims.type())) {
                    var authority = new SimpleGrantedAuthority("ROLE_" + claims.role().name());
                    var authentication = new UsernamePasswordAuthenticationToken(
                            String.valueOf(claims.userId()), null, List.of(authority));
                    SecurityContextHolder.getContext().setAuthentication(authentication);
                }
            } catch (JwtException | IllegalArgumentException ignored) {
                // invalid token -> request proceeds unauthenticated; entry point returns 401
            }
        }
        chain.doFilter(request, response);
    }
}
```

Replace `SecurityConfig` with the final version:

```java
package com.avnagems.api.config;

import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

@Configuration
@EnableWebSecurity
public class SecurityConfig {

    private final JwtAuthFilter jwtAuthFilter;

    public SecurityConfig(JwtAuthFilter jwtAuthFilter) {
        this.jwtAuthFilter = jwtAuthFilter;
    }

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        return http
                .csrf(csrf -> csrf.disable())
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(reqs -> reqs
                        .requestMatchers("/api/auth/register", "/api/auth/login",
                                         "/api/auth/refresh", "/api/health").permitAll()
                        .requestMatchers("/api/admin/**").hasRole("ADMIN")
                        .anyRequest().authenticated())
                .exceptionHandling(ex -> ex
                        .authenticationEntryPoint((req, res, e) -> {
                            res.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
                            res.setContentType("application/json");
                            res.getWriter().write("{\"code\":\"UNAUTHENTICATED\",\"message\":\"Authentication required\"}");
                        })
                        .accessDeniedHandler((req, res, e) -> {
                            res.setStatus(HttpServletResponse.SC_FORBIDDEN);
                            res.setContentType("application/json");
                            res.getWriter().write("{\"code\":\"FORBIDDEN\",\"message\":\"Insufficient permissions\"}");
                        }))
                .addFilterBefore(jwtAuthFilter, UsernamePasswordAuthenticationFilter.class)
                .build();
    }
}
```

Note `/api/auth/me` is intentionally NOT in `permitAll` — it requires authentication.

Add to `AuthController`:

```java
    @GetMapping("/me")
    public AuthResponse.UserSummary me(java.security.Principal principal) {
        return auth.currentUser(Long.valueOf(principal.getName()));
    }
```

Add to `AuthService`:

```java
    public AuthResponse.UserSummary currentUser(Long userId) {
        User user = users.findById(userId)
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED,
                        CODE_INVALID_TOKEN, "User no longer exists"));
        return new AuthResponse.UserSummary(
                user.getId(), user.getName(), user.getEmail(), user.getRole());
    }
```

- [ ] **Step 4: Run test to verify it passes; run full suite**

Run: `cd backend && ./mvnw test`
Expected: ALL tests pass (Tasks 1–7). If `HealthControllerTest` breaks under the new config, add `@AutoConfigureMockMvc(addFilters = false)` to it (it's a slice test; the security chain is covered by `ProtectedRouteIT`).

- [ ] **Step 5: Commit**

```bash
git add backend/src
git commit -m "feat: JWT auth filter, role-protected routes, /api/auth/me

Co-Authored-By: Claude Opus 4.8 <noreply@anthropic.com>"
```

---

### Task 8: React scaffold + auth UI

**Files:**
- Create: `frontend/` via Vite scaffold (`package.json`, `vite.config.ts`, `index.html`, `src/main.tsx`, …)
- Create: `frontend/src/api/client.ts`
- Create: `frontend/src/auth/AuthContext.tsx`
- Create: `frontend/src/auth/ProtectedRoute.tsx`
- Create: `frontend/src/pages/LoginPage.tsx`
- Create: `frontend/src/pages/RegisterPage.tsx`
- Create: `frontend/src/pages/HomePage.tsx`
- Create: `frontend/src/App.tsx` (replace scaffold)
- Test: `frontend/src/api/client.test.ts`

**Interfaces:**
- Consumes: backend endpoints from Tasks 5–7.
- Produces: `api<T>(path, options)` fetch wrapper (attaches Bearer token, auto-refreshes once on 401, throws `ApiClientError {code, message, status}`); `useAuth()` hook exposing `{user, login, register, logout}`; `<ProtectedRoute>` wrapper. Phase 2+ frontend work builds on `api()` and `useAuth()`.

- [ ] **Step 1: Scaffold Vite app**

```bash
cd /Users/megha/Desktop/avna-gems
npm create vite@latest frontend -- --template react-ts
cd frontend && npm install && npm install react-router-dom && npm install -D vitest
```

Add to `frontend/vite.config.ts` inside `defineConfig({...})`:

```ts
  server: {
    proxy: {
      '/api': 'http://localhost:8080',
    },
  },
  test: {
    environment: 'node',
  },
```

(Import `defineConfig` from `'vitest/config'` instead of `'vite'` so the `test` key typechecks.)

Add to `frontend/package.json` scripts: `"test": "vitest run"`.

- [ ] **Step 2: Write the failing client test**

`frontend/src/api/client.test.ts`:

```ts
import { afterEach, describe, expect, it, vi } from 'vitest'
import { api, ApiClientError, tokenStore } from './client'

describe('api client', () => {
  afterEach(() => {
    vi.restoreAllMocks()
    tokenStore.clear()
  })

  it('attaches bearer token when present', async () => {
    tokenStore.set({ accessToken: 'AT', refreshToken: 'RT' })
    const fetchMock = vi.fn().mockResolvedValue(
      new Response(JSON.stringify({ ok: true }), { status: 200 }))
    vi.stubGlobal('fetch', fetchMock)

    await api('/api/auth/me')

    const headers = fetchMock.mock.calls[0][1].headers as Record<string, string>
    expect(headers['Authorization']).toBe('Bearer AT')
  })

  it('throws ApiClientError with code from body on failure', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(
      new Response(JSON.stringify({ code: 'EMAIL_TAKEN', message: 'taken' }), { status: 409 })))

    await expect(api('/api/auth/register', { method: 'POST', body: {} }))
      .rejects.toMatchObject({ code: 'EMAIL_TAKEN', status: 409 })
  })

  it('refreshes once on 401 then retries original request', async () => {
    tokenStore.set({ accessToken: 'STALE', refreshToken: 'RT' })
    const fetchMock = vi.fn()
      // original request -> 401
      .mockResolvedValueOnce(new Response(JSON.stringify({ code: 'UNAUTHENTICATED', message: '' }), { status: 401 }))
      // refresh call -> new pair
      .mockResolvedValueOnce(new Response(JSON.stringify({ accessToken: 'FRESH', refreshToken: 'RT2', user: {} }), { status: 200 }))
      // retried request -> 200
      .mockResolvedValueOnce(new Response(JSON.stringify({ email: 'x' }), { status: 200 }))
    vi.stubGlobal('fetch', fetchMock)

    const result = await api<{ email: string }>('/api/auth/me')

    expect(result.email).toBe('x')
    expect(tokenStore.get()?.accessToken).toBe('FRESH')
    expect(fetchMock).toHaveBeenCalledTimes(3)
  })
})
```

- [ ] **Step 3: Run test to verify it fails**

Run: `cd frontend && npm test`
Expected: FAIL — `./client` module not found.

- [ ] **Step 4: Implement the client**

`frontend/src/api/client.ts`:

```ts
export interface TokenPair {
  accessToken: string
  refreshToken: string
}

const STORAGE_KEY = 'avna.tokens'

export const tokenStore = {
  get(): TokenPair | null {
    const raw = localStorage.getItem(STORAGE_KEY)
    return raw ? (JSON.parse(raw) as TokenPair) : null
  },
  set(tokens: TokenPair) {
    localStorage.setItem(STORAGE_KEY, JSON.stringify(tokens))
  },
  clear() {
    localStorage.removeItem(STORAGE_KEY)
  },
}

export class ApiClientError extends Error {
  constructor(
    public code: string,
    message: string,
    public status: number,
  ) {
    super(message)
  }
}

interface ApiOptions {
  method?: string
  body?: unknown
}

async function rawRequest(path: string, options: ApiOptions): Promise<Response> {
  const headers: Record<string, string> = { 'Content-Type': 'application/json' }
  const tokens = tokenStore.get()
  if (tokens) headers['Authorization'] = `Bearer ${tokens.accessToken}`
  return fetch(path, {
    method: options.method ?? 'GET',
    headers,
    body: options.body !== undefined ? JSON.stringify(options.body) : undefined,
  })
}

async function tryRefresh(): Promise<boolean> {
  const tokens = tokenStore.get()
  if (!tokens) return false
  const res = await fetch('/api/auth/refresh', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ refreshToken: tokens.refreshToken }),
  })
  if (!res.ok) {
    tokenStore.clear()
    return false
  }
  const body = (await res.json()) as TokenPair
  tokenStore.set({ accessToken: body.accessToken, refreshToken: body.refreshToken })
  return true
}

export async function api<T>(path: string, options: ApiOptions = {}): Promise<T> {
  let res = await rawRequest(path, options)
  if (res.status === 401 && !path.startsWith('/api/auth/refresh')) {
    if (await tryRefresh()) {
      res = await rawRequest(path, options)
    }
  }
  if (!res.ok) {
    const body = await res.json().catch(() => ({ code: 'UNKNOWN', message: res.statusText }))
    throw new ApiClientError(body.code ?? 'UNKNOWN', body.message ?? '', res.status)
  }
  return (await res.json()) as T
}
```

Note: the test runs in a `node` vitest environment — add a tiny localStorage shim at the top of `client.test.ts` if `localStorage` is undefined:

```ts
if (typeof localStorage === 'undefined') {
  const store = new Map<string, string>()
  vi.stubGlobal('localStorage', {
    getItem: (k: string) => store.get(k) ?? null,
    setItem: (k: string, v: string) => void store.set(k, v),
    removeItem: (k: string) => void store.delete(k),
  })
}
```

- [ ] **Step 5: Run test to verify it passes**

Run: `cd frontend && npm test`
Expected: PASS (3 tests).

- [ ] **Step 6: Implement auth context, pages, routing**

`frontend/src/auth/AuthContext.tsx`:

```tsx
import { createContext, useContext, useEffect, useState, type ReactNode } from 'react'
import { api, tokenStore } from '../api/client'

export interface AuthUser {
  id: number
  name: string
  email: string
  role: 'CUSTOMER' | 'ADMIN'
}

interface AuthResponse {
  accessToken: string
  refreshToken: string
  user: AuthUser
}

interface AuthContextValue {
  user: AuthUser | null
  loading: boolean
  login: (email: string, password: string) => Promise<void>
  register: (name: string, email: string, phone: string, password: string) => Promise<void>
  logout: () => void
}

const AuthContext = createContext<AuthContextValue | null>(null)

export function AuthProvider({ children }: { children: ReactNode }) {
  const [user, setUser] = useState<AuthUser | null>(null)
  const [loading, setLoading] = useState(true)

  useEffect(() => {
    if (!tokenStore.get()) {
      setLoading(false)
      return
    }
    api<AuthUser>('/api/auth/me')
      .then(setUser)
      .catch(() => tokenStore.clear())
      .finally(() => setLoading(false))
  }, [])

  const applyAuth = (res: AuthResponse) => {
    tokenStore.set({ accessToken: res.accessToken, refreshToken: res.refreshToken })
    setUser(res.user)
  }

  const login = async (email: string, password: string) => {
    applyAuth(await api<AuthResponse>('/api/auth/login', { method: 'POST', body: { email, password } }))
  }

  const register = async (name: string, email: string, phone: string, password: string) => {
    applyAuth(await api<AuthResponse>('/api/auth/register', { method: 'POST', body: { name, email, phone, password } }))
  }

  const logout = () => {
    tokenStore.clear()
    setUser(null)
  }

  return (
    <AuthContext.Provider value={{ user, loading, login, register, logout }}>
      {children}
    </AuthContext.Provider>
  )
}

export function useAuth(): AuthContextValue {
  const ctx = useContext(AuthContext)
  if (!ctx) throw new Error('useAuth must be used within AuthProvider')
  return ctx
}
```

`frontend/src/auth/ProtectedRoute.tsx`:

```tsx
import { Navigate } from 'react-router-dom'
import { useAuth } from './AuthContext'
import type { ReactNode } from 'react'

export function ProtectedRoute({ children }: { children: ReactNode }) {
  const { user, loading } = useAuth()
  if (loading) return <p>Loading…</p>
  if (!user) return <Navigate to="/login" replace />
  return <>{children}</>
}
```

`frontend/src/pages/LoginPage.tsx`:

```tsx
import { useState, type FormEvent } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { useAuth } from '../auth/AuthContext'
import { ApiClientError } from '../api/client'

export function LoginPage() {
  const { login } = useAuth()
  const navigate = useNavigate()
  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')
  const [error, setError] = useState<string | null>(null)

  const onSubmit = async (e: FormEvent) => {
    e.preventDefault()
    setError(null)
    try {
      await login(email, password)
      navigate('/')
    } catch (err) {
      setError(err instanceof ApiClientError ? err.message : 'Something went wrong')
    }
  }

  return (
    <main>
      <h1>Sign in to Avna Gems</h1>
      <form onSubmit={onSubmit}>
        <label>Email <input type="email" value={email} onChange={e => setEmail(e.target.value)} required /></label>
        <label>Password <input type="password" value={password} onChange={e => setPassword(e.target.value)} required /></label>
        {error && <p role="alert">{error}</p>}
        <button type="submit">Sign in</button>
      </form>
      <p>New here? <Link to="/register">Create an account</Link></p>
    </main>
  )
}
```

`frontend/src/pages/RegisterPage.tsx`:

```tsx
import { useState, type FormEvent } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { useAuth } from '../auth/AuthContext'
import { ApiClientError } from '../api/client'

export function RegisterPage() {
  const { register } = useAuth()
  const navigate = useNavigate()
  const [name, setName] = useState('')
  const [email, setEmail] = useState('')
  const [phone, setPhone] = useState('')
  const [password, setPassword] = useState('')
  const [error, setError] = useState<string | null>(null)

  const onSubmit = async (e: FormEvent) => {
    e.preventDefault()
    setError(null)
    try {
      await register(name, email, phone, password)
      navigate('/')
    } catch (err) {
      setError(err instanceof ApiClientError ? err.message : 'Something went wrong')
    }
  }

  return (
    <main>
      <h1>Create your Avna Gems account</h1>
      <form onSubmit={onSubmit}>
        <label>Name <input value={name} onChange={e => setName(e.target.value)} required /></label>
        <label>Email <input type="email" value={email} onChange={e => setEmail(e.target.value)} required /></label>
        <label>Phone <input value={phone} onChange={e => setPhone(e.target.value)} pattern="\d{10}" required /></label>
        <label>Password <input type="password" value={password} onChange={e => setPassword(e.target.value)} minLength={8} required /></label>
        {error && <p role="alert">{error}</p>}
        <button type="submit">Create account</button>
      </form>
      <p>Already registered? <Link to="/login">Sign in</Link></p>
    </main>
  )
}
```

`frontend/src/pages/HomePage.tsx`:

```tsx
import { useAuth } from '../auth/AuthContext'

export function HomePage() {
  const { user, logout } = useAuth()
  return (
    <main>
      <h1>Avna Gems</h1>
      <p>Welcome, {user?.name}</p>
      <button onClick={logout}>Sign out</button>
    </main>
  )
}
```

`frontend/src/App.tsx` (replace scaffold contents):

```tsx
import { BrowserRouter, Route, Routes } from 'react-router-dom'
import { AuthProvider } from './auth/AuthContext'
import { ProtectedRoute } from './auth/ProtectedRoute'
import { HomePage } from './pages/HomePage'
import { LoginPage } from './pages/LoginPage'
import { RegisterPage } from './pages/RegisterPage'

export default function App() {
  return (
    <AuthProvider>
      <BrowserRouter>
        <Routes>
          <Route path="/login" element={<LoginPage />} />
          <Route path="/register" element={<RegisterPage />} />
          <Route path="/" element={<ProtectedRoute><HomePage /></ProtectedRoute>} />
        </Routes>
      </BrowserRouter>
    </AuthProvider>
  )
}
```

- [ ] **Step 7: Verify build and tests**

Run: `cd frontend && npm test && npm run build`
Expected: tests PASS; `tsc`/Vite build succeeds with no errors.

- [ ] **Step 8: Commit**

```bash
git add frontend
git commit -m "feat: React scaffold with auth pages and API client

Co-Authored-By: Claude Opus 4.8 <noreply@anthropic.com>"
```

---

### Task 9: End-to-end smoke verification

**Files:**
- Create: `docker-compose.yml` (Postgres for local dev)
- Create: `README.md`

**Interfaces:**
- Consumes: everything above.
- Produces: verified working register → login → home flow in a real browser; documented dev setup.

- [ ] **Step 1: Create `docker-compose.yml` at repo root**

```yaml
services:
  postgres:
    image: postgres:16-alpine
    environment:
      POSTGRES_DB: avnagems
      POSTGRES_USER: avnagems
      POSTGRES_PASSWORD: avnagems
    ports:
      - "5432:5432"
    volumes:
      - pgdata:/var/lib/postgresql/data
volumes:
  pgdata:
```

- [ ] **Step 2: Create `README.md`**

```markdown
# Avna Gems

D2C crystals e-commerce. Spring Boot backend (`backend/`), React frontend (`frontend/`).

## Local development

1. `docker compose up -d` — starts PostgreSQL on :5432
2. `export AVNA_JWT_SECRET=$(openssl rand -base64 64 | tr -d '\n')`
3. `cd backend && ./mvnw spring-boot:run` — API on :8080
4. `cd frontend && npm run dev` — UI on :5173 (proxies /api to :8080)

## Tests

- Backend: `cd backend && ./mvnw test` (requires Docker for Testcontainers)
- Frontend: `cd frontend && npm test`

## Design

See `docs/specs/2026-07-15-avna-gems-ecommerce-design.md`.
```

- [ ] **Step 3: Run the full stack and smoke-test in the browser**

```bash
docker compose up -d
export AVNA_JWT_SECRET=$(openssl rand -base64 64 | tr -d '\n')
(cd backend && ./mvnw spring-boot:run &)
(cd frontend && npm run dev &)
```

Then in a browser at `http://localhost:5173`:
1. Visiting `/` unauthenticated redirects to `/login`. Expected: login form.
2. Register a new account via `/register`. Expected: lands on `/` showing "Welcome, <name>".
3. Sign out, sign back in with the same credentials. Expected: welcome screen again.
4. `curl http://localhost:8080/api/health` → `{"status":"UP"}`.
5. `curl http://localhost:8080/api/auth/me` → 401 `{"code":"UNAUTHENTICATED",...}`.

- [ ] **Step 4: Run both full test suites one last time**

Run: `cd backend && ./mvnw test` and `cd frontend && npm test`
Expected: everything green.

- [ ] **Step 5: Commit**

```bash
git add docker-compose.yml README.md
git commit -m "chore: local dev compose and README

Co-Authored-By: Claude Opus 4.8 <noreply@anthropic.com>"
```

---

## Out of scope for this plan (later phases)

- Catalog/products (Phase 2), cart/orders/COD (Phase 3), Razorpay (Phase 4), reviews/content (Phase 5), admin UI/reports/deployment (Phase 6).
- Admin user creation UI — for now an ADMIN is created by manually updating the DB row (`UPDATE users SET role='ADMIN' WHERE email='...'`); Phase 6 revisits.
- Email/SMS, password reset, rate limiting on auth endpoints (worth adding in Phase 6 hardening).
