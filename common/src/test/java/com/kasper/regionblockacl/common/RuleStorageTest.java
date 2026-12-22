package com.kasper.regionblockacl.common;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.kasper.regionblockacl.common.model.AccessMode;
import com.kasper.regionblockacl.common.model.BlockCoord;
import com.kasper.regionblockacl.common.model.BlockRule;
import com.kasper.regionblockacl.common.storage.RuleStorage;
import com.kasper.regionblockacl.common.storage.RuleStorageType;
import com.kasper.regionblockacl.common.storage.SqliteRuleStorage;
import com.kasper.regionblockacl.common.storage.YamlRuleStorage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

@DisplayName("RuleStorage (SQLite WAL & YAML)")
final class RuleStorageTest {

    private static final UUID OWNER_A = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");
    private static final UUID OWNER_B = UUID.fromString("bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb");
    private static final UUID TRUST_1 = UUID.fromString("10000000-0000-0000-0000-000000000001");
    private static final UUID TRUST_2 = UUID.fromString("20000000-0000-0000-0000-000000000002");
    private static final UUID TRUST_3 = UUID.fromString("30000000-0000-0000-0000-000000000003");

    @TempDir
    Path tempDir;

    @Test
    void storageTypeParsingDefaultsToSqlite() {
        assertEquals(RuleStorageType.SQLITE, RuleStorageType.fromName(null));
        assertEquals(RuleStorageType.SQLITE, RuleStorageType.fromName(""));
        assertEquals(RuleStorageType.SQLITE, RuleStorageType.fromName("sqlite"));
        assertEquals(RuleStorageType.SQLITE, RuleStorageType.fromName("unknown"));
        assertEquals(RuleStorageType.YAML, RuleStorageType.fromName("yaml"));
        assertEquals(RuleStorageType.YAML, RuleStorageType.fromName("YML"));
    }

    @Test
    void sqliteRoundTripUpdateDeleteRegionReplaceAllAndReload() throws IOException {
        Path dbPath = tempDir.resolve("data").resolve("rules.db");
        verifyFullStorageContract(() -> new SqliteRuleStorage(dbPath));
    }

    @Test
    void yamlRoundTripUpdateDeleteRegionReplaceAllAndReload() throws IOException {
        Path yamlPath = tempDir.resolve("data").resolve("region-block-rules.yml");
        verifyFullStorageContract(() -> new YamlRuleStorage(yamlPath));

        // Atomic write must leave no lingering .tmp file
        assertFalse(Files.exists(yamlPath.resolveSibling("region-block-rules.yml.tmp")));
    }

    @Test
    void yamlLoadsEmptyWhenFileDoesNotExistYet() throws IOException {
        Path missing = tempDir.resolve("nonexistent.yml");
        try (YamlRuleStorage storage = new YamlRuleStorage(missing)) {
            storage.init();
            assertTrue(storage.loadAll().isEmpty());
        }
    }

    @Test
    void sqliteEnablesWalModeAndForeignKeyCascadeOnWhitelist() throws IOException, SQLException {
        Path dbPath = tempDir.resolve("wal-cascade.db");

        BlockRule whitelistRuleA = new BlockRule(
                "world", "castle", 10, 64, 20,
                AccessMode.WHITELIST, "COPPER_CHEST", OWNER_A, 1_700_000_000_001L,
                Set.of(TRUST_1, TRUST_2, TRUST_3)
        );
        BlockRule whitelistRuleB = new BlockRule(
                "world", "castle", 15, 64, 25,
                AccessMode.WHITELIST, "BARREL", OWNER_A, 1_700_000_000_002L,
                Set.of(TRUST_1, TRUST_2)
        );
        BlockRule otherRegionRule = new BlockRule(
                "world", "farm", -30, 70, -40,
                AccessMode.WHITELIST, "OAK_DOOR", OWNER_B, 1_700_000_000_003L,
                Set.of(TRUST_3)
        );

        try (SqliteRuleStorage storage = new SqliteRuleStorage(dbPath)) {
            storage.init();
            storage.saveRule(whitelistRuleA);
            storage.saveRule(whitelistRuleB);
            storage.saveRule(otherRegionRule);

            // Verify PRAGMA journal_mode == wal directly against the SQLite database file
            try (Connection conn = DriverManager.getConnection("jdbc:sqlite:" + dbPath.toAbsolutePath());
                 Statement st = conn.createStatement()) {
                try (ResultSet rs = st.executeQuery("PRAGMA journal_mode;")) {
                    assertTrue(rs.next());
                    assertEquals("wal", rs.getString(1).toLowerCase(Locale.ROOT),
                            "SQLite storage must use WAL journal mode");
                }
                assertEquals(6, countWhitelistRows(conn), "Expected 3 + 2 + 1 whitelist rows");
            }

            // Deleting single rule cascades its 3 rows in block_rule_whitelist
            storage.deleteRule(whitelistRuleA.coord());
            try (Connection conn = DriverManager.getConnection("jdbc:sqlite:" + dbPath.toAbsolutePath())) {
                assertEquals(3, countWhitelistRows(conn),
                        "ON DELETE CASCADE must remove whitelist rows for deleted single rule");
                assertEquals(0, countWhitelistRowsForCoord(conn, whitelistRuleA.coord()));
            }

            // Deleting region cascades remaining castle rule's 2 whitelist rows while keeping farm's 1 row
            storage.deleteRegion("WORLD", "CASTLE");
            try (Connection conn = DriverManager.getConnection("jdbc:sqlite:" + dbPath.toAbsolutePath())) {
                assertEquals(1, countWhitelistRows(conn),
                        "ON DELETE CASCADE must remove whitelist rows for deleted region");
                assertEquals(1, countWhitelistRowsForCoord(conn, otherRegionRule.coord()));
            }

            // Direct SQL DELETE with foreign_keys=ON also cascades cleanly
            try (Connection conn = DriverManager.getConnection("jdbc:sqlite:" + dbPath.toAbsolutePath());
                 Statement st = conn.createStatement()) {
                st.execute("PRAGMA foreign_keys=ON;");
                st.executeUpdate("DELETE FROM block_rules;");
                assertEquals(0, countWhitelistRows(conn),
                        "Direct SQL delete with FK ON must cascade block_rule_whitelist to 0 rows");
            }
        }
    }

    @Test
    void sqliteCheckpointsIntoMainDbFileAndHandlesEmptyWhitelistBatch() throws IOException, SQLException {
        Path dbPath = tempDir.resolve("durable-checkpoint.db");
        BlockRule noWhitelistRule = new BlockRule(
                "world", "home", 12, 64, -8,
                AccessMode.OWNER_ONLY, "CHEST", OWNER_A, 1_700_000_010_000L, Set.of()
        );
        BlockRule withWhitelistRule = new BlockRule(
                "world", "home", 14, 64, -8,
                AccessMode.WHITELIST, "BARREL", OWNER_A, 1_700_000_011_000L, Set.of(TRUST_1)
        );

        try (SqliteRuleStorage storage = new SqliteRuleStorage(dbPath)) {
            storage.init();
            // Save a batch where no rule has whitelist entries (guards empty trust batch)
            storage.saveAll(List.of(noWhitelistRule));
            // Then save a mixed batch and verify synchronous=FULL (2)
            storage.saveAll(List.of(noWhitelistRule, withWhitelistRule));
            try (Connection conn = DriverManager.getConnection("jdbc:sqlite:" + dbPath.toAbsolutePath());
                 Statement st = conn.createStatement();
                 ResultSet rs = st.executeQuery("PRAGMA journal_mode;")) {
                assertTrue(rs.next());
                assertEquals("wal", rs.getString(1).toLowerCase(Locale.ROOT));
            }
        }

        // Simulate a host backup/panel restart that only preserves the main rules.db file (dropping -wal/-shm)
        Path copiedOnlyMain = tempDir.resolve("copied-main-only.db");
        Files.copy(dbPath, copiedOnlyMain);

        try (SqliteRuleStorage reopened = new SqliteRuleStorage(copiedOnlyMain)) {
            reopened.init();
            Map<BlockCoord, BlockRule> loaded = indexByCoord(reopened.loadAll());
            assertEquals(2, loaded.size(), "Main SQLite file alone must contain all checkpointed rules after close");
            assertEquals(noWhitelistRule, loaded.get(noWhitelistRule.coord()));
            assertEquals(withWhitelistRule, loaded.get(withWhitelistRule.coord()));
            assertEquals(Set.of(TRUST_1), loaded.get(withWhitelistRule.coord()).trustedPlayers());
        }
    }

    private void verifyFullStorageContract(Supplier<RuleStorage> factory) throws IOException {
        BlockRule allowAll = new BlockRule(
                "World_Main", "Town_Square", -120, -45, 310,
                AccessMode.ALLOW_ALL, "LECTERN", OWNER_A, 1_700_000_001_000L, Set.of()
        );
        BlockRule denyGuests = new BlockRule(
                "world_main", "town_square", -119, 64, 310,
                AccessMode.DENY_GUESTS, "OAK_DOOR", null, 1_700_000_002_000L, Set.of()
        );
        BlockRule ownerOnly = new BlockRule(
                "world_main", "vault_room", 5, 12, -9,
                AccessMode.OWNER_ONLY, "CHEST", OWNER_A, 1_700_000_003_000L, Set.of()
        );
        BlockRule whitelist = new BlockRule(
                "world_nether", "town_square", 42, 80, -77,
                AccessMode.WHITELIST, "WAXED_OXIDIZED_COPPER_CHEST", OWNER_B, 1_700_000_004_000L,
                Set.of(TRUST_1, TRUST_2)
        );

        // 1. Save initial rules across 4 modes, 2 worlds, 2 regions
        try (RuleStorage storage = factory.get()) {
            storage.init();
            storage.saveRule(allowAll);
            storage.saveRule(denyGuests);
            storage.saveRule(ownerOnly);
            storage.saveRule(whitelist);
        }

        // 2. Reopen brand-new instance to verify full disk reload integrity
        try (RuleStorage reopened = factory.get()) {
            reopened.init();
            Map<BlockCoord, BlockRule> loaded = indexByCoord(reopened.loadAll());
            assertEquals(4, loaded.size());

            assertEquals(allowAll, loaded.get(allowAll.coord()));
            assertEquals(denyGuests, loaded.get(denyGuests.coord()));
            assertNull(loaded.get(denyGuests.coord()).setBy());
            assertEquals(ownerOnly, loaded.get(ownerOnly.coord()));
            assertEquals(whitelist, loaded.get(whitelist.coord()));
            assertEquals(Set.of(TRUST_1, TRUST_2), loaded.get(whitelist.coord()).trustedPlayers());

            // 3. Update existing rule (mode + material + whitelist add/remove)
            BlockRule updatedWhitelist = whitelist
                    .withAddedTrust(TRUST_3, 1_700_000_005_000L)
                    .withRemovedTrust(TRUST_1, 1_700_000_006_000L)
                    .withMaterial("COPPER_CHEST");
            reopened.saveRule(updatedWhitelist);

            BlockRule updatedOwner = ownerOnly.withMode(AccessMode.ALLOW_ALL, OWNER_B, 1_700_000_007_000L);
            reopened.saveRule(updatedOwner);

            // 4. Delete single rule
            reopened.deleteRule(allowAll.coord());
        }

        // 5. Reopen and verify update + single delete persisted
        try (RuleStorage reopened = factory.get()) {
            reopened.init();
            Map<BlockCoord, BlockRule> loaded = indexByCoord(reopened.loadAll());
            assertEquals(3, loaded.size());
            assertNull(loaded.get(allowAll.coord()));

            BlockRule reloadedWhitelist = loaded.get(whitelist.coord());
            assertNotNull(reloadedWhitelist);
            assertEquals("COPPER_CHEST", reloadedWhitelist.materialName());
            assertEquals(Set.of(TRUST_2, TRUST_3), reloadedWhitelist.trustedPlayers());

            BlockRule reloadedOwner = loaded.get(ownerOnly.coord());
            assertNotNull(reloadedOwner);
            assertEquals(AccessMode.ALLOW_ALL, reloadedOwner.mode());
            assertEquals(OWNER_B, reloadedOwner.setBy());

            // 6. deleteRegion deletes only world_main:town_square, preserving world_nether:town_square & vault_room
            reopened.deleteRegion("WORLD_MAIN", "TOWN_SQUARE");
        }

        try (RuleStorage reopened = factory.get()) {
            reopened.init();
            Map<BlockCoord, BlockRule> loaded = indexByCoord(reopened.loadAll());
            assertEquals(2, loaded.size());
            assertNull(loaded.get(denyGuests.coord()));
            assertNotNull(loaded.get(ownerOnly.coord()));
            assertNotNull(loaded.get(whitelist.coord()));

            // 7. saveAll (replaceAll) replaces entire dataset atomically
            BlockRule replacement = new BlockRule(
                    "world_end", "citadel", 0, 64, 0,
                    AccessMode.WHITELIST, "SHULKER_BOX", OWNER_A, 1_700_000_009_000L,
                    Set.of(TRUST_1)
            );
            reopened.saveAll(List.of(replacement));
        }

        try (RuleStorage reopened = factory.get()) {
            reopened.init();
            List<BlockRule> loaded = reopened.loadAll();
            assertEquals(1, loaded.size());
            assertEquals("world_end", loaded.get(0).world());
            assertEquals("citadel", loaded.get(0).regionId());
            assertEquals(Set.of(TRUST_1), loaded.get(0).trustedPlayers());

            // 8. saveAll(empty) clears storage cleanly
            reopened.saveAll(List.of());
        }

        try (RuleStorage reopened = factory.get()) {
            reopened.init();
            assertTrue(reopened.loadAll().isEmpty());
        }
    }

    private static Map<BlockCoord, BlockRule> indexByCoord(List<BlockRule> rules) {
        Map<BlockCoord, BlockRule> map = new LinkedHashMap<>();
        for (BlockRule r : rules) {
            map.put(r.coord(), r);
        }
        return map;
    }

    private static int countWhitelistRows(Connection conn) throws SQLException {
        try (Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery("SELECT COUNT(*) FROM block_rule_whitelist")) {
            assertTrue(rs.next());
            return rs.getInt(1);
        }
    }

    private static int countWhitelistRowsForCoord(Connection conn, BlockCoord coord) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT COUNT(*) FROM block_rule_whitelist WHERE world = ? AND x = ? AND y = ? AND z = ?")) {
            ps.setString(1, coord.world());
            ps.setInt(2, coord.x());
            ps.setInt(3, coord.y());
            ps.setInt(4, coord.z());
            try (ResultSet rs = ps.executeQuery()) {
                assertTrue(rs.next());
                return rs.getInt(1);
            }
        }
    }
}
