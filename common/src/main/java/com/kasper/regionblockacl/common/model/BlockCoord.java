package com.kasper.regionblockacl.common.model;

import java.util.Locale;
import java.util.Objects;

/**
 * Immutable canonical coordinate key for a physical block in a world.
 */
public record BlockCoord(String world, int x, int y, int z) implements Comparable<BlockCoord> {

    public BlockCoord {
        Objects.requireNonNull(world, "world");
        if (world.isBlank()) {
            throw new IllegalArgumentException("world must not be blank");
        }
        world = world.toLowerCase(Locale.ROOT);
    }

    public static BlockCoord of(String world, int x, int y, int z) {
        return new BlockCoord(world, x, y, z);
    }

    public BlockCoord offset(int dx, int dy, int dz) {
        return new BlockCoord(world, x + dx, y + dy, z + dz);
    }

    public String serializeKey() {
        return x + "_" + y + "_" + z;
    }

    public String coordsLabel() {
        return x + ", " + y + ", " + z;
    }

    public static BlockCoord parseKey(String world, String serializedKey) {
        if (world == null || world.isBlank() || serializedKey == null || serializedKey.isBlank()) {
            return null;
        }
        String[] parts = serializedKey.split("_");
        if (parts.length != 3) {
            return null;
        }
        try {
            int x = Integer.parseInt(parts[0]);
            int y = Integer.parseInt(parts[1]);
            int z = Integer.parseInt(parts[2]);
            return new BlockCoord(world, x, y, z);
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    @Override
    public int compareTo(BlockCoord other) {
        Objects.requireNonNull(other, "other");
        int cmp = this.world.compareTo(other.world);
        if (cmp != 0) {
            return cmp;
        }
        cmp = Integer.compare(this.x, other.x);
        if (cmp != 0) {
            return cmp;
        }
        cmp = Integer.compare(this.y, other.y);
        if (cmp != 0) {
            return cmp;
        }
        return Integer.compare(this.z, other.z);
    }
}
