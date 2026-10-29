package com.quiz.config;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Fixes a real gotcha with seeding IDENTITY-column tables via data.sql:
 * inserting explicit ID values (as our demo quiz seed does, so its rows have
 * stable, predictable IDs) does NOT advance the database's underlying
 * auto-increment sequence on H2. Left alone, the very first quiz a user
 * creates *through the app* — where Hibernate lets the DB auto-generate the
 * ID — collides with an already-used seeded ID and fails with a primary-key
 * violation.
 *
 * This runs once per startup, after data.sql has been applied (Spring Boot
 * runs ApplicationRunners after the datasource/schema/data initialization
 * phase), and pushes each affected table's sequence past its current max ID.
 * It's idempotent and safe to run every time, including against an empty
 * table or a database with no seed-related gap at all.
 */
@Component
@RequiredArgsConstructor
@Slf4j
@Order(0)
public class IdentitySequenceSyncRunner implements ApplicationRunner {

    private static final String[] SEEDED_TABLES = {"quiz", "question"};

    private final JdbcTemplate jdbcTemplate;

    @Override
    public void run(ApplicationArguments args) {
        for (String table : SEEDED_TABLES) {
            try {
                Long maxId = jdbcTemplate.queryForObject(
                        "SELECT COALESCE(MAX(id), 0) FROM " + table, Long.class);
                long nextId = (maxId == null ? 0 : maxId) + 1;
                jdbcTemplate.execute("ALTER TABLE " + table + " ALTER COLUMN id RESTART WITH " + nextId);
                log.debug("Synced identity sequence for '{}' to start at {}", table, nextId);
            } catch (Exception ex) {
                // Non-fatal: on a database flavor where this syntax differs, we skip
                // rather than block application startup. H2 (the default) is unaffected.
                log.warn("Could not sync identity sequence for table '{}': {}", table, ex.getMessage());
            }
        }
    }
}
