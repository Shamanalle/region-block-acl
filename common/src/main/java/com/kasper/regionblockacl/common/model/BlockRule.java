package com.kasper.regionblockacl.common.model;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * Immutable ACL rule bound to a canonical block coordinate inside a WorldGuard region.
 */
public record BlockRule(
        String world,
        String regionId,
        int x,
        int y,
        int z,
        AccessMode mode,
        String materialName,
        UUID setBy,
        long updatedAtMs,
        Set<UUID> trustedPlayers
) {

    public BlockRule {
        Objects.requireNonNull(world, "world");
        Objects.requireNonNull(regionId, "regionId");
        Objects.requireNonNull(mode, "mode");
        if (world.isBlank()) {
            throw new IllegalArgumentException("world must not be blank");
        }
        if (regionId.isBlank()) {
            throw new IllegalArgumentException("regionId must not be blank");
        }
        world = world.toLowerCase(Locale.ROOT);
        regionId = regionId.toLowerCase(Locale.ROOT);
        materialName = (materialName == null || materialName.isBlank())
                ? "CHEST"
                : materialName.toUpperCase(Locale.ROOT);

        if (trustedPlayers == null || trustedPlayers.isEmpty()) {
            trustedPlayers = Set.of();
        } else {
            LinkedHashSet<UUID> copy = new LinkedHashSet<>(trustedPlayers.size());
            for (UUID uid : trustedPlayers) {
                if (uid != null) {
                    copy.add(uid);
                }
            }
            trustedPlayers = copy.isEmpty() ? Set.of() : Collections.unmodifiableSet(copy);
        }
    }

    public BlockRule(
            String world,
            String regionId,
            int x,
            int y,
            int z,
            AccessMode mode,
            String materialName,
            UUID setBy,
            long updatedAtMs
    ) {
        this(world, regionId, x, y, z, mode, materialName, setBy, updatedAtMs, Set.of());
    }

    public BlockCoord coord() {
        return new BlockCoord(world, x, y, z);
    }

    public String regionKey() {
        return makeRegionKey(world, regionId);
    }

    public static String makeRegionKey(String world, String regionId) {
        Objects.requireNonNull(world, "world");
        Objects.requireNonNull(regionId, "regionId");
        return world.toLowerCase(Locale.ROOT) + ":" + regionId.toLowerCase(Locale.ROOT);
    }

    public boolean isTrusted(UUID playerId) {
        return playerId != null && trustedPlayers.contains(playerId);
    }

    public BlockRule withMode(AccessMode newMode, UUID actor, long nowMs) {
        return new BlockRule(world, regionId, x, y, z, newMode, materialName, actor, nowMs, trustedPlayers);
    }

    public BlockRule withMaterial(String newMaterial) {
        return new BlockRule(world, regionId, x, y, z, mode, newMaterial, setBy, updatedAtMs, trustedPlayers);
    }

    public BlockRule withTrustedPlayers(Collection<UUID> trusted, long nowMs) {
        Set<UUID> next = trusted == null ? Set.of() : new LinkedHashSet<>(trusted);
        return new BlockRule(world, regionId, x, y, z, mode, materialName, setBy, nowMs, next);
    }

    public BlockRule withAddedTrust(UUID playerId, long nowMs) {
        Objects.requireNonNull(playerId, "playerId");
        LinkedHashSet<UUID> next = new LinkedHashSet<>(trustedPlayers);
        next.add(playerId);
        return new BlockRule(world, regionId, x, y, z, mode, materialName, setBy, nowMs, next);
    }

    public BlockRule withRemovedTrust(UUID playerId, long nowMs) {
        if (playerId == null || !trustedPlayers.contains(playerId)) {
            return this;
        }
        LinkedHashSet<UUID> next = new LinkedHashSet<>(trustedPlayers);
        next.remove(playerId);
        return new BlockRule(world, regionId, x, y, z, mode, materialName, setBy, nowMs, next);
    }

    public BlockRule rekeyed(String newWorld, int newX, int newY, int newZ, String newMaterial, long nowMs) {
        return new BlockRule(
                newWorld,
                regionId,
                newX,
                newY,
                newZ,
                mode,
                newMaterial,
                setBy,
                nowMs,
                trustedPlayers
        );
    }
}
