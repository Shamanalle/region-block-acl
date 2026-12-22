package com.kasper.regionblockacl.common.storage;

import com.kasper.regionblockacl.common.model.AccessMode;
import com.kasper.regionblockacl.common.model.BlockCoord;
import com.kasper.regionblockacl.common.model.BlockRule;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * SQLite WAL-backed {@link RuleStorage} implementation with foreign-key cascading whitelists and atomic transactions.
 */
public final class SqliteRuleStorage implements RuleStorage {

    private final Path dbPath;
    private final Object lock = new Object();
    private Connection connection;

    public SqliteRuleStorage(Path dbPath) {
        this.dbPath = Objects.requireNonNull(dbPath, "dbPath");
    }

    @Override
    public void init() throws IOException {
        synchronized (lock) {
            Path parent = dbPath.toAbsolutePath().getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            try {
                Class.forName("org.sqlite.JDBC");
            } catch (ClassNotFoundException ignored) {
                // Driver may already be registered via ServiceLoader
            }
            try {
                ensureConnection();
                try (Statement st = connection.createStatement()) {
                    st.execute("PRAGMA journal_mode=WAL;");
                    st.execute("PRAGMA synchronous=FULL;");
                    st.execute("PRAGMA wal_autocheckpoint=100;");
                    st.execute("PRAGMA foreign_keys=ON;");
                    st.execute("PRAGMA busy_timeout=5000;");
                    st.execute("""
                            CREATE TABLE IF NOT EXISTS block_rules (
                                world TEXT NOT NULL,
                                x INTEGER NOT NULL,
                                y INTEGER NOT NULL,
                                z INTEGER NOT NULL,
                                region_id TEXT NOT NULL,
                                mode TEXT NOT NULL,
                                material TEXT NOT NULL,
                                set_by TEXT,
                                updated_at INTEGER NOT NULL,
                                PRIMARY KEY (world, x, y, z)
                            );
                            """);
                    st.execute("""
                            CREATE INDEX IF NOT EXISTS idx_block_rules_region
                            ON block_rules (world, region_id);
                            """);
                    st.execute("""
                            CREATE TABLE IF NOT EXISTS block_rule_whitelist (
                                world TEXT NOT NULL,
                                x INTEGER NOT NULL,
                                y INTEGER NOT NULL,
                                z INTEGER NOT NULL,
                                player_uuid TEXT NOT NULL,
                                PRIMARY KEY (world, x, y, z, player_uuid),
                                FOREIGN KEY (world, x, y, z)
                                    REFERENCES block_rules (world, x, y, z)
                                    ON DELETE CASCADE
                            );
                            """);
                }
            } catch (SQLException ex) {
                throw new IOException("Failed to initialize SQLite storage at " + dbPath, ex);
            }
        }
    }

    @Override
    public List<BlockRule> loadAll() throws IOException {
        synchronized (lock) {
            try {
                ensureConnection();
                Map<BlockCoord, Set<UUID>> whitelists = new LinkedHashMap<>();
                try (PreparedStatement ps = connection.prepareStatement(
                        "SELECT world, x, y, z, player_uuid FROM block_rule_whitelist");
                     ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        String world = rs.getString(1);
                        if (world == null || world.isBlank()) {
                            continue;
                        }
                        BlockCoord coord = new BlockCoord(world, rs.getInt(2), rs.getInt(3), rs.getInt(4));
                        UUID trusted = parseUuidSafe(rs.getString(5));
                        if (trusted != null) {
                            whitelists.computeIfAbsent(coord, k -> new LinkedHashSet<>()).add(trusted);
                        }
                    }
                }

                List<BlockRule> out = new ArrayList<>();
                try (PreparedStatement ps = connection.prepareStatement(
                        "SELECT world, x, y, z, region_id, mode, material, set_by, updated_at FROM block_rules");
                     ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        String world = rs.getString(1);
                        int x = rs.getInt(2);
                        int y = rs.getInt(3);
                        int z = rs.getInt(4);
                        String regionId = rs.getString(5);
                        AccessMode mode = AccessMode.fromName(rs.getString(6));
                        String material = rs.getString(7);
                        UUID setBy = parseUuidSafe(rs.getString(8));
                        long updatedAt = rs.getLong(9);
                        if (world == null || world.isBlank() || regionId == null || regionId.isBlank() || mode == null) {
                            continue;
                        }
                        BlockCoord coord = new BlockCoord(world, x, y, z);
                        Set<UUID> trusted = whitelists.getOrDefault(coord, Set.of());
                        out.add(new BlockRule(world, regionId, x, y, z, mode, material, setBy, updatedAt, trusted));
                    }
                }
                return out;
            } catch (SQLException ex) {
                throw new IOException("Failed to load block rules from SQLite", ex);
            }
        }
    }

    @Override
    public void saveRule(BlockRule rule) throws IOException {
        Objects.requireNonNull(rule, "rule");
        synchronized (lock) {
            try {
                ensureConnection();
                boolean prevAutoCommit = connection.getAutoCommit();
                connection.setAutoCommit(false);
                try {
                    upsertRuleInTransaction(rule);
                    connection.commit();
                } catch (SQLException ex) {
                    rollbackQuietly();
                    throw ex;
                } finally {
                    connection.setAutoCommit(prevAutoCommit);
                }
                checkpointQuietly("PASSIVE");
            } catch (SQLException ex) {
                throw new IOException("Failed to save rule " + rule.coord(), ex);
            }
        }
    }

    @Override
    public void deleteRule(BlockCoord coord) throws IOException {
        Objects.requireNonNull(coord, "coord");
        synchronized (lock) {
            try {
                ensureConnection();
                try (PreparedStatement ps = connection.prepareStatement(
                        "DELETE FROM block_rules WHERE world = ? AND x = ? AND y = ? AND z = ?")) {
                    ps.setString(1, coord.world());
                    ps.setInt(2, coord.x());
                    ps.setInt(3, coord.y());
                    ps.setInt(4, coord.z());
                    ps.executeUpdate();
                }
                checkpointQuietly("PASSIVE");
            } catch (SQLException ex) {
                throw new IOException("Failed to delete rule at " + coord, ex);
            }
        }
    }

    @Override
    public void deleteRegion(String world, String regionId) throws IOException {
        Objects.requireNonNull(world, "world");
        Objects.requireNonNull(regionId, "regionId");
        synchronized (lock) {
            try {
                ensureConnection();
                try (PreparedStatement ps = connection.prepareStatement(
                        "DELETE FROM block_rules WHERE world = ? AND region_id = ?")) {
                    ps.setString(1, world.toLowerCase(Locale.ROOT));
                    ps.setString(2, regionId.toLowerCase(Locale.ROOT));
                    ps.executeUpdate();
                }
                checkpointQuietly("PASSIVE");
            } catch (SQLException ex) {
                throw new IOException("Failed to delete region rules for " + world + ":" + regionId, ex);
            }
        }
    }

    @Override
    public void saveAll(Collection<BlockRule> rules) throws IOException {
        Objects.requireNonNull(rules, "rules");
        synchronized (lock) {
            try {
                ensureConnection();
                boolean prevAutoCommit = connection.getAutoCommit();
                connection.setAutoCommit(false);
                try {
                    try (Statement st = connection.createStatement()) {
                        st.executeUpdate("DELETE FROM block_rules");
                    }
                    try (PreparedStatement insertRule = connection.prepareStatement("""
                            INSERT INTO block_rules (world, x, y, z, region_id, mode, material, set_by, updated_at)
                            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                            """);
                         PreparedStatement insertTrust = connection.prepareStatement("""
                            INSERT INTO block_rule_whitelist (world, x, y, z, player_uuid)
                            VALUES (?, ?, ?, ?, ?)
                            """)) {
                        int ruleBatchCount = 0;
                        int trustBatchCount = 0;
                        for (BlockRule rule : rules) {
                            if (rule == null) {
                                continue;
                            }
                            insertRule.setString(1, rule.world());
                            insertRule.setInt(2, rule.x());
                            insertRule.setInt(3, rule.y());
                            insertRule.setInt(4, rule.z());
                            insertRule.setString(5, rule.regionId());
                            insertRule.setString(6, rule.mode().name());
                            insertRule.setString(7, rule.materialName());
                            if (rule.setBy() != null) {
                                insertRule.setString(8, rule.setBy().toString());
                            } else {
                                insertRule.setNull(8, Types.VARCHAR);
                            }
                            insertRule.setLong(9, rule.updatedAtMs());
                            insertRule.addBatch();
                            ruleBatchCount++;

                            for (UUID trusted : rule.trustedPlayers()) {
                                insertTrust.setString(1, rule.world());
                                insertTrust.setInt(2, rule.x());
                                insertTrust.setInt(3, rule.y());
                                insertTrust.setInt(4, rule.z());
                                insertTrust.setString(5, trusted.toString());
                                insertTrust.addBatch();
                                trustBatchCount++;
                            }
                        }
                        if (ruleBatchCount > 0) {
                            insertRule.executeBatch();
                        }
                        if (trustBatchCount > 0) {
                            insertTrust.executeBatch();
                        }
                    }
                    connection.commit();
                } catch (SQLException ex) {
                    rollbackQuietly();
                    throw ex;
                } finally {
                    connection.setAutoCommit(prevAutoCommit);
                }
                checkpointQuietly("PASSIVE");
            } catch (SQLException ex) {
                throw new IOException("Failed to save all rules to SQLite", ex);
            }
        }
    }

    @Override
    public void close() throws IOException {
        synchronized (lock) {
            if (connection != null) {
                try {
                    checkpointQuietly("TRUNCATE");
                    connection.close();
                } catch (SQLException ex) {
                    throw new IOException("Failed to close SQLite connection", ex);
                } finally {
                    connection = null;
                }
            }
        }
    }

    private void ensureConnection() throws SQLException {
        if (connection == null || connection.isClosed()) {
            String jdbcUrl = "jdbc:sqlite:" + dbPath.toAbsolutePath();
            connection = DriverManager.getConnection(jdbcUrl);
            try (Statement st = connection.createStatement()) {
                st.execute("PRAGMA synchronous=FULL;");
                st.execute("PRAGMA wal_autocheckpoint=100;");
                st.execute("PRAGMA foreign_keys=ON;");
                st.execute("PRAGMA busy_timeout=5000;");
            }
        }
    }

    private void checkpointQuietly(String mode) {
        try {
            if (connection != null && !connection.isClosed()) {
                try (Statement st = connection.createStatement()) {
                    st.execute("PRAGMA wal_checkpoint(" + mode + ");");
                }
            }
        } catch (SQLException ignored) {
            // Checkpoint is best-effort durability polish; transaction is already committed
        }
    }

    private void upsertRuleInTransaction(BlockRule rule) throws SQLException {
        try (PreparedStatement upsert = connection.prepareStatement("""
                INSERT INTO block_rules (world, x, y, z, region_id, mode, material, set_by, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                ON CONFLICT(world, x, y, z) DO UPDATE SET
                    region_id = excluded.region_id,
                    mode = excluded.mode,
                    material = excluded.material,
                    set_by = excluded.set_by,
                    updated_at = excluded.updated_at
                """)) {
            upsert.setString(1, rule.world());
            upsert.setInt(2, rule.x());
            upsert.setInt(3, rule.y());
            upsert.setInt(4, rule.z());
            upsert.setString(5, rule.regionId());
            upsert.setString(6, rule.mode().name());
            upsert.setString(7, rule.materialName());
            if (rule.setBy() != null) {
                upsert.setString(8, rule.setBy().toString());
            } else {
                upsert.setNull(8, Types.VARCHAR);
            }
            upsert.setLong(9, rule.updatedAtMs());
            upsert.executeUpdate();
        }

        try (PreparedStatement delTrust = connection.prepareStatement(
                "DELETE FROM block_rule_whitelist WHERE world = ? AND x = ? AND y = ? AND z = ?")) {
            delTrust.setString(1, rule.world());
            delTrust.setInt(2, rule.x());
            delTrust.setInt(3, rule.y());
            delTrust.setInt(4, rule.z());
            delTrust.executeUpdate();
        }

        if (!rule.trustedPlayers().isEmpty()) {
            try (PreparedStatement insTrust = connection.prepareStatement(
                    "INSERT INTO block_rule_whitelist (world, x, y, z, player_uuid) VALUES (?, ?, ?, ?, ?)")) {
                for (UUID trusted : rule.trustedPlayers()) {
                    insTrust.setString(1, rule.world());
                    insTrust.setInt(2, rule.x());
                    insTrust.setInt(3, rule.y());
                    insTrust.setInt(4, rule.z());
                    insTrust.setString(5, trusted.toString());
                    insTrust.addBatch();
                }
                insTrust.executeBatch();
            }
        }
    }

    private void rollbackQuietly() {
        try {
            if (connection != null && !connection.isClosed()) {
                connection.rollback();
            }
        } catch (SQLException ignored) {
            // Preserve original exception
        }
    }

    private static UUID parseUuidSafe(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return UUID.fromString(raw.trim());
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }
}
