package com.nodeshare.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

@SpringBootTest
@ActiveProfiles("test")
@Testcontainers
class FlywaySchemaMigrationIT {

    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>(DockerImageName.parse("postgres:16-alpine"));

    private static final Set<String> TABLES = Set.of("users", "nodes", "offers", "rentals", "transactions", "node_metrics");
    private static final Set<String> SECONDARY_INDEXES = Set.of(
            "idx_nodes_owner_id", "idx_offers_node_id", "idx_offers_service_type_enabled",
            "idx_rentals_customer_id", "idx_rentals_offer_id", "idx_rentals_status_expires_at",
            "idx_node_metrics_node_id_recorded_at");

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private TransactionTemplate transactionTemplate;

    @DynamicPropertySource
    static void configureDataSource(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @Test
    void migratesCanonicalSchemaAndEnforcesItsIntegrity() {
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM flyway_schema_history WHERE version = '1' AND success = TRUE", Integer.class))
                .isEqualTo(1);
        assertSchemaMetadata();

        long providerId = insertUser("provider@example.test");
        long customerId = insertUser("customer@example.test");
        long nodeId = insertNode(providerId);
        long offerId = insertOffer(nodeId);
        long rentalId = insertRental(customerId, offerId, "ACTIVE", null, 2, 0, 0);
        insertTransaction(rentalId);
        insertMetric(nodeId);

        assertThat(jdbcTemplate.queryForObject(
                "SELECT virtual_balance = 0.00 AND is_provider AND is_customer FROM users WHERE id = ?", Boolean.class, providerId))
                .isTrue();
        assertThat(jdbcTemplate.queryForObject("SELECT version = 0 FROM nodes WHERE id = ?", Boolean.class, nodeId)).isTrue();
        assertThat(jdbcTemplate.queryForObject("SELECT enabled FROM offers WHERE id = ?", Boolean.class, offerId)).isTrue();
        assertThat(jdbcTemplate.queryForObject("SELECT created_at IS NOT NULL FROM transactions WHERE rental_id = ?", Boolean.class, rentalId))
                .isTrue();
        assertThat(jdbcTemplate.queryForObject("SELECT recorded_at IS NOT NULL FROM node_metrics WHERE node_id = ?", Boolean.class, nodeId))
                .isTrue();
        updateRentalToTerminated(rentalId);

        assertRejected(() -> jdbcTemplate.update("INSERT INTO users (email, password_hash) VALUES (?, 'hash')", "provider@example.test"));
        assertRejected(() -> jdbcTemplate.update(
                "INSERT INTO users (email, password_hash, virtual_balance) VALUES ('negative@example.test', 'hash', -1)"));
        assertRejected(() -> insertNode(providerId, "BROKEN"));
        assertRejected(() -> insertOffer(nodeId, "INVALID", 1));
        assertRejected(() -> insertOffer(nodeId, "VPS", -1));
        assertRejected(() -> insertRental(customerId, offerId, "ACTIVE", null, 0, 0, 0));
        assertRejected(() -> insertRental(customerId, offerId, "REQUESTED", null, 1, 0, 0));
        assertRejected(() -> insertRental(customerId, offerId, "REJECTED", null, 1, 0, 0));
        assertRejected(() -> insertRentalWithDates(customerId, offerId, "ACTIVE", null,
                Timestamp.from(Instant.parse("2026-01-02T00:00:00Z")), Timestamp.from(Instant.parse("2026-01-01T00:00:00Z"))));
        assertRejected(() -> insertRental(customerId, offerId, "ACTIVE", Timestamp.from(Instant.now()), 1, 0, 0));
        assertRejected(() -> insertRental(customerId, offerId, "TERMINATED", null, 1, 0, 0));
        assertRejected(() -> insertRental(customerId, offerId, "EXPIRED", null, 1, 0, 0));
        assertRejected(() -> insertTransaction(rentalId));
        assertRejected(() -> insertMetric(nodeId, "ONLINE", 100.01));
        assertRejected(() -> insertMetric(nodeId, "ONLINE", -0.01));
        assertRejected(() -> jdbcTemplate.update("DELETE FROM users WHERE id = ?", providerId));
    }

    private void assertSchemaMetadata() {
        List<String> tableNames = jdbcTemplate.queryForList(
                "SELECT table_name FROM information_schema.tables WHERE table_schema = current_schema() " +
                        "AND table_type = 'BASE TABLE' AND table_name IN (?, ?, ?, ?, ?, ?)",
                String.class, "users", "nodes", "offers", "rentals", "transactions", "node_metrics");
        assertThat(Set.copyOf(tableNames)).isEqualTo(TABLES);

        List<String> columnDefinitions = jdbcTemplate.queryForList(
                "SELECT table_name || ':' || string_agg(column_name, ',' ORDER BY ordinal_position) " +
                        "FROM information_schema.columns WHERE table_schema = current_schema() " +
                        "AND table_name IN (?, ?, ?, ?, ?, ?) GROUP BY table_name",
                String.class, "users", "nodes", "offers", "rentals", "transactions", "node_metrics");
        assertThat(Set.copyOf(columnDefinitions)).containsExactlyInAnyOrder(
                "users:id,email,password_hash,virtual_balance,is_provider,is_customer",
                "nodes:id,owner_id,cpu_units,ram_mb,disk_gb,status,version",
                "offers:id,node_id,service_type,hourly_rate,max_cpu,max_ram,max_disk,enabled",
                "rentals:id,customer_id,offer_id,cpu,ram,disk,status,agreed_rate,charge,starts_at,expires_at,instance_ref,released_at",
                "transactions:id,rental_id,amount,type,created_at",
                "node_metrics:id,node_id,recorded_at,status,cpu_load,ram_used");

        List<Map<String, Object>> nullableColumns = jdbcTemplate.queryForList(
                "SELECT table_name, column_name FROM information_schema.columns WHERE table_schema = current_schema() " +
                        "AND table_name IN (?, ?, ?, ?, ?, ?) AND is_nullable = 'YES'",
                "users", "nodes", "offers", "rentals", "transactions", "node_metrics");
        assertThat(nullableColumns).containsExactlyInAnyOrder(
                Map.of("table_name", "rentals", "column_name", "instance_ref"),
                Map.of("table_name", "rentals", "column_name", "released_at"));

        Integer foreignKeyCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM information_schema.referential_constraints rc " +
                        "JOIN information_schema.table_constraints tc USING (constraint_catalog, constraint_schema, constraint_name) " +
                        "WHERE tc.table_schema = current_schema() AND tc.constraint_type = 'FOREIGN KEY' AND rc.delete_rule = 'RESTRICT'",
                Integer.class);
        assertThat(foreignKeyCount).isEqualTo(6);

        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM pg_constraint c JOIN pg_class t ON t.oid = c.conrelid " +
                        "WHERE t.relnamespace = current_schema()::regnamespace AND c.contype = 'u' " +
                        "AND ((t.relname = 'users' AND pg_get_constraintdef(c.oid) = 'UNIQUE (email)') " +
                        "OR (t.relname = 'transactions' AND pg_get_constraintdef(c.oid) = 'UNIQUE (rental_id, type)'))",
                Integer.class)).isEqualTo(2);

        List<String> indexNames = jdbcTemplate.queryForList(
                "SELECT indexname FROM pg_indexes WHERE schemaname = current_schema() AND indexname IN (?, ?, ?, ?, ?, ?, ?)",
                String.class, SECONDARY_INDEXES.toArray());
        assertThat(Set.copyOf(indexNames)).isEqualTo(SECONDARY_INDEXES);
    }

    private long insertUser(String email) {
        return jdbcTemplate.queryForObject(
                "INSERT INTO users (email, password_hash) VALUES (?, 'hash') RETURNING id", Long.class, email);
    }

    private long insertNode(long ownerId) {
        return insertNode(ownerId, "ONLINE");
    }

    private long insertNode(long ownerId, String status) {
        return jdbcTemplate.queryForObject(
                "INSERT INTO nodes (owner_id, cpu_units, ram_mb, disk_gb, status) VALUES (?, 8, 16384, 500, ?) RETURNING id",
                Long.class, ownerId, status);
    }

    private long insertOffer(long nodeId) {
        return insertOffer(nodeId, "VPS", 1);
    }

    private long insertOffer(long nodeId, String serviceType, double hourlyRate) {
        return jdbcTemplate.queryForObject(
                "INSERT INTO offers (node_id, service_type, hourly_rate, max_cpu, max_ram, max_disk) " +
                        "VALUES (?, ?, ?, 8, 16384, 500) RETURNING id",
                Long.class, nodeId, serviceType, hourlyRate);
    }

    private long insertRental(long customerId, long offerId, String status, Timestamp releasedAt, int cpu, int ram, int disk) {
        Instant startsAt = Instant.parse("2026-01-01T00:00:00Z");
        return insertRentalWithDates(customerId, offerId, status, releasedAt,
                Timestamp.from(startsAt), Timestamp.from(startsAt.plusSeconds(3600)), cpu, ram, disk);
    }

    private long insertRentalWithDates(
            long customerId, long offerId, String status, Timestamp releasedAt, Timestamp startsAt, Timestamp expiresAt) {
        return insertRentalWithDates(customerId, offerId, status, releasedAt, startsAt, expiresAt, 1, 0, 0);
    }

    private long insertRentalWithDates(
            long customerId, long offerId, String status, Timestamp releasedAt,
            Timestamp startsAt, Timestamp expiresAt, int cpu, int ram, int disk) {
        return jdbcTemplate.queryForObject(
                "INSERT INTO rentals (customer_id, offer_id, cpu, ram, disk, status, agreed_rate, charge, starts_at, expires_at, released_at) " +
                        "VALUES (?, ?, ?, ?, ?, ?, 1, 2, ?, ?, ?) RETURNING id",
                Long.class, customerId, offerId, cpu, ram, disk, status, startsAt, expiresAt, releasedAt);
    }

    private void insertTransaction(long rentalId) {
        jdbcTemplate.update("INSERT INTO transactions (rental_id, amount, type) VALUES (?, 2, 'CHARGE')", rentalId);
    }

    private void insertMetric(long nodeId) {
        insertMetric(nodeId, "ONLINE", 50);
    }

    private void insertMetric(long nodeId, String status, double cpuLoad) {
        jdbcTemplate.update(
                "INSERT INTO node_metrics (node_id, status, cpu_load, ram_used) VALUES (?, ?, ?, 1024)",
                nodeId, status, cpuLoad);
    }

    private void updateRentalToTerminated(long rentalId) {
        jdbcTemplate.update("UPDATE rentals SET status = 'TERMINATED', released_at = NOW() WHERE id = ?", rentalId);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT status = 'TERMINATED' AND released_at IS NOT NULL FROM rentals WHERE id = ?", Boolean.class, rentalId))
                .isTrue();
    }

    private void assertRejected(Runnable operation) {
        assertThrows(DataIntegrityViolationException.class,
                () -> transactionTemplate.executeWithoutResult(status -> operation.run()));
    }
}
