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
