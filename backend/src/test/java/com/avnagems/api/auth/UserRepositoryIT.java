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
