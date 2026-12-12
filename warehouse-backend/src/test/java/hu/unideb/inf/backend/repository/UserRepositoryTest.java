package hu.unideb.inf.backend.repository;

import hu.unideb.inf.backend.model.entity.UserEntity;
import hu.unideb.inf.core.enums.Role;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.context.ActiveProfiles;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DataJpaTest
@ActiveProfiles("test")
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class UserRepositoryTest {

    @Autowired
    private UserRepository userRepository;

    @Test
    @DisplayName("Felhasználó mentése, lekérdezése és @Version növekedése")
    void persistQueryAndUpdateUser() {
        UserEntity admin = new UserEntity("c5_admin", "$2a$10$hash1", "Admin Béla", Role.ADMIN, true);
        UserEntity inactiveWorker = new UserEntity("c5_inactive", "$2a$10$hash2", "Inaktív János", Role.WORKER, false);
        List<UserEntity> saved = userRepository.saveAllAndFlush(List.of(admin, inactiveWorker));
        UserEntity savedAdmin = saved.get(0);

        assertNotNull(savedAdmin.getId());
        assertNotNull(savedAdmin.getCreatedAt());
        assertNotNull(savedAdmin.getUpdatedAt());
        assertEquals(0L, savedAdmin.getVersion());

        Optional<UserEntity> found = userRepository.findByUsername("c5_admin");
        assertTrue(found.isPresent());
        assertEquals(Role.ADMIN, found.get().getRole());
        assertTrue(userRepository.existsByUsername("c5_admin"));
        assertFalse(userRepository.existsByUsername("missing_user"));

        List<UserEntity> activeUsers = userRepository.findAllByActiveTrue();
        assertTrue(activeUsers.stream().anyMatch(u -> "c5_admin".equals(u.getUsername())));
        assertFalse(activeUsers.stream().anyMatch(u -> "c5_inactive".equals(u.getUsername())));

        List<UserEntity> admins = userRepository.findByRole(Role.ADMIN);
        assertTrue(admins.stream().anyMatch(u -> "c5_admin".equals(u.getUsername())));

        savedAdmin.setFullName("Admin Béla Módosított");
        UserEntity updated = userRepository.saveAndFlush(savedAdmin);
        assertEquals(1L, updated.getVersion());
    }

    @Test
    @DisplayName("Felhasználónév egyediségi kényszer ellenőrzése")
    void uniqueUsernameConstraintEnforced() {
        userRepository.saveAndFlush(new UserEntity("dup_user", "$2a$10$hash1", "Első", Role.DISPATCHER, true));

        UserEntity duplicate = new UserEntity("dup_user", "$2a$10$hash2", "Második", Role.WORKER, true);
        assertThrows(DataIntegrityViolationException.class, () -> userRepository.saveAndFlush(duplicate));
    }

    @Test
    @DisplayName("UserEntity getters, setters, equals, hashCode és toString ellenőrzése")
    void userEntityMethods() {
        UserEntity u1 = new UserEntity();
        u1.setId(1L);
        u1.setUsername("tester");
        u1.setPasswordHash("$2a$10$secret");
        u1.setFullName("Teszt Elek");
        u1.setRole(Role.DISPATCHER);
        u1.setActive(true);
        u1.setVersion(2L);
        Instant now = Instant.now();
        u1.setCreatedAt(now);
        u1.setUpdatedAt(now);

        assertEquals(1L, u1.getId());
        assertEquals("tester", u1.getUsername());
        assertEquals("$2a$10$secret", u1.getPasswordHash());
        assertEquals("Teszt Elek", u1.getFullName());
        assertEquals(Role.DISPATCHER, u1.getRole());
        assertTrue(u1.isActive());
        assertEquals(2L, u1.getVersion());
        assertEquals(now, u1.getCreatedAt());
        assertEquals(now, u1.getUpdatedAt());

        UserEntity u2 = new UserEntity("tester", "$2a$10$other", "Más", Role.ADMIN, false);
        u2.setId(1L);
        UserEntity u3 = new UserEntity("other_user", "$2a$10$other", "Más", Role.ADMIN, false);
        u3.setId(2L);

        assertEquals(u1, u1);
        assertEquals(u1, u2);
        assertNotEquals(u1, u3);
        assertNotEquals(u1, null);
        assertNotEquals(u1, "string");
        assertEquals(u1.hashCode(), u2.hashCode());
        assertTrue(u1.toString().contains("tester"));
        assertFalse(u1.toString().contains("$2a$10$secret"));

        u1.onCreate();
        u1.onUpdate();
    }

    @Test
    @DisplayName("V6 dev seed szkript érvényessége és demó jelszavak BCrypt egyezése")
    void devSeedMigrationRunsCleanlyAndHasValidBcryptPasswords() throws Exception {
        String url = "jdbc:h2:mem:seed_verify_db;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1";
        Flyway flyway = Flyway.configure()
                .dataSource(url, "sa", "")
                .locations("classpath:db/migration", "classpath:db/seed")
                .load();

        var result = flyway.migrate();
        assertEquals(9, result.migrationsExecuted);

        BCryptPasswordEncoder encoder = new BCryptPasswordEncoder(10);
        try (Connection conn = DriverManager.getConnection(url, "sa", "");
             Statement st = conn.createStatement()) {
            try (ResultSet rs = st.executeQuery("SELECT username, password_hash, active FROM users")) {
                int count = 0;
                int inactiveCount = 0;
                while (rs.next()) {
                    count++;
                    String username = rs.getString("username");
                    String hash = rs.getString("password_hash");
                    boolean active = rs.getBoolean("active");
                    if (!active) {
                        inactiveCount++;
                    }
                    switch (username) {
                        case "admin", "varga.eszter" -> {
                            assertTrue(encoder.matches("Admin123!", hash));
                            assertTrue(active);
                        }
                        case "dispatcher", "nagy.petra" -> {
                            assertTrue(encoder.matches("Dispatcher123!", hash));
                            assertTrue(active);
                        }
                        case "worker", "toth.bence", "kiss.laszlo" -> {
                            assertTrue(encoder.matches("Worker123!", hash));
                            assertTrue(active);
                        }
                        case "inaktiv.user" -> {
                            assertTrue(encoder.matches("Worker123!", hash));
                            assertFalse(active);
                        }
                        default -> throw new AssertionError("Unexpected seeded user: " + username);
                    }
                }
                assertEquals(8, count);
                assertEquals(1, inactiveCount);
            }

            // Verify every shelf's current_weight_kg and current_volume_m3 exactly match its seeded inventory_items
            try (ResultSet rs = st.executeQuery("""
                    SELECT s.code,
                           s.current_weight_kg,
                           COALESCE(SUM(ii.quantity * p.unit_weight_kg), 0) AS calc_weight,
                           s.current_volume_m3,
                           COALESCE(SUM(ii.quantity * p.unit_volume_m3), 0) AS calc_volume
                    FROM shelves s
                    LEFT JOIN inventory_items ii ON ii.shelf_id = s.id
                    LEFT JOIN lots l ON l.id = ii.lot_id
                    LEFT JOIN products p ON p.id = l.product_id
                    GROUP BY s.id, s.code, s.current_weight_kg, s.current_volume_m3
                    """)) {
                int shelfCount = 0;
                while (rs.next()) {
                    shelfCount++;
                    assertEquals(0, rs.getBigDecimal("current_weight_kg").compareTo(rs.getBigDecimal("calc_weight")),
                            "Weight mismatch on shelf " + rs.getString("code"));
                    assertEquals(0, rs.getBigDecimal("current_volume_m3").compareTo(rs.getBigDecimal("calc_volume")),
                            "Volume mismatch on shelf " + rs.getString("code"));
                }
                assertEquals(10, shelfCount);
            }

            // Verify every inventory_item's reserved_quantity matches ACTIVE stock_reservations sum
            try (ResultSet rs = st.executeQuery("""
                    SELECT ii.id,
                           ii.reserved_quantity,
                           COALESCE(SUM(CASE WHEN sr.status = 'ACTIVE' THEN sr.quantity ELSE 0 END), 0) AS calc_reserved
                    FROM inventory_items ii
                    LEFT JOIN stock_reservations sr ON sr.inventory_item_id = ii.id
                    GROUP BY ii.id, ii.reserved_quantity
                    """)) {
                int itemCount = 0;
                while (rs.next()) {
                    itemCount++;
                    assertEquals(rs.getInt("calc_reserved"), rs.getInt("reserved_quantity"),
                            "Reserved quantity mismatch on inventory item " + rs.getLong("id"));
                }
                assertEquals(17, itemCount);
            }

            // Verify V8 enforces ON DELETE RESTRICT on delivery_order_lines and task_lines
            st.executeUpdate("""
                    INSERT INTO delivery_orders (do_number, customer_name, status, created_by, version, created_at, updated_at)
                    VALUES ('DO-V8-RESTRICT', 'Restrict Test', 'OPEN',
                            (SELECT id FROM users WHERE username = 'dispatcher'), 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                    """);
            st.executeUpdate("""
                    INSERT INTO delivery_order_lines (delivery_order_id, line_no, product_id, quantity, picked_quantity)
                    VALUES ((SELECT id FROM delivery_orders WHERE do_number = 'DO-V8-RESTRICT'),
                            1,
                            (SELECT id FROM products WHERE sku = 'SKU-WATER-01'),
                            5,
                            0)
                    """);
            assertThrows(SQLException.class, () -> st.executeUpdate(
                    "DELETE FROM delivery_orders WHERE do_number = 'DO-V8-RESTRICT'"
            ));

            st.executeUpdate("""
                    INSERT INTO tasks (task_type, status, priority, created_by, note, version, created_at)
                    VALUES ('PUTAWAY', 'PENDING', 3,
                            (SELECT id FROM users WHERE username = 'dispatcher'),
                            'TASK-V8-RESTRICT', 0, CURRENT_TIMESTAMP)
                    """);
            st.executeUpdate("""
                    INSERT INTO task_lines (task_id, line_no, lot_id, target_shelf_id, target_tier_level, quantity, confirmed_quantity)
                    VALUES ((SELECT id FROM tasks WHERE note = 'TASK-V8-RESTRICT'),
                            1,
                            (SELECT id FROM lots WHERE lot_number = 'LOT-WATER-2026-01'),
                            (SELECT id FROM shelves WHERE code = 'S-NORM-01'),
                            0,
                            3,
                            0)
                    """);
            assertThrows(SQLException.class, () -> st.executeUpdate(
                    "DELETE FROM tasks WHERE note = 'TASK-V8-RESTRICT'"
            ));

            // Verify V9 standardized legacy V6 audit_events actions without altering V6 checksum
            try (ResultSet rs = st.executeQuery("""
                    SELECT COUNT(*) AS legacy_count
                    FROM audit_events
                    WHERE action IN ('CREATED', 'UPDATED', 'DEACTIVATED', 'ACCEPTED', 'COMPLETED', 'CANCELLED')
                    """)) {
                assertTrue(rs.next());
                assertEquals(0, rs.getInt("legacy_count"));
            }
            try (ResultSet rs = st.executeQuery(
                    "SELECT COUNT(*) AS normalized_count FROM audit_events WHERE action IN ('CREATE', 'COMPLETE')"
            )) {
                assertTrue(rs.next());
                assertEquals(5, rs.getInt("normalized_count"));
            }
        }
    }
}
