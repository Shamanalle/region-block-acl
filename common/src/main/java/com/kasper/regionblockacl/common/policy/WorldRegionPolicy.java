package com.kasper.regionblockacl.common.policy;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;

/**
 * Configurable world, region, and material eligibility policy for RegionBlockACL.
 */
public final class WorldRegionPolicy {

    private final Set<String> allowedWorlds;
    private final Set<String> blockedWorlds;
    private final Set<String> blockedRegions;
    private final Set<String> blockedMaterials;
    private final boolean allowBedsOnlyInNormalWorld;

    public WorldRegionPolicy(
            Collection<String> allowedWorlds,
            Collection<String> blockedWorlds,
            Collection<String> blockedRegions,
            Collection<String> blockedMaterials,
            boolean allowBedsOnlyInNormalWorld
    ) {
        this.allowedWorlds = normalizeLower(allowedWorlds);
        this.blockedWorlds = normalizeLower(blockedWorlds);
        Set<String> regions = new LinkedHashSet<>(normalizeLower(blockedRegions));
        regions.add("__global__");
        this.blockedRegions = Collections.unmodifiableSet(regions);
        this.blockedMaterials = normalizeUpper(blockedMaterials);
        this.allowBedsOnlyInNormalWorld = allowBedsOnlyInNormalWorld;
    }

    public static WorldRegionPolicy defaults() {
        return new WorldRegionPolicy(Set.of(), Set.of(), Set.of("__global__"), Set.of(), true);
    }

    public boolean isWorldAllowed(String worldName) {
        if (worldName == null || worldName.isBlank()) {
            return false;
        }
        String lower = worldName.toLowerCase(Locale.ROOT);
        if (blockedWorlds.contains(lower)) {
            return false;
        }
        if (!allowedWorlds.isEmpty()) {
            return allowedWorlds.contains(lower);
        }
        return true;
    }

    public boolean isRegionBlocked(String regionId) {
        if (regionId == null || regionId.isBlank()) {
            return true;
        }
        return blockedRegions.contains(regionId.toLowerCase(Locale.ROOT));
    }

    public boolean isMaterialBlocked(String materialName) {
        if (materialName == null || materialName.isBlank()) {
            return true;
        }
        return blockedMaterials.contains(materialName.toUpperCase(Locale.ROOT));
    }

    public boolean isBedAllowedInEnvironment(boolean isNormalWorld) {
        return !allowBedsOnlyInNormalWorld || isNormalWorld;
    }

    public Set<String> allowedWorlds() {
        return allowedWorlds;
    }

    public Set<String> blockedWorlds() {
        return blockedWorlds;
    }

    public Set<String> blockedRegions() {
        return blockedRegions;
    }

    public Set<String> blockedMaterials() {
        return blockedMaterials;
    }

    public boolean allowBedsOnlyInNormalWorld() {
        return allowBedsOnlyInNormalWorld;
    }

    private static Set<String> normalizeLower(Collection<String> input) {
        if (input == null || input.isEmpty()) {
            return Set.of();
        }
        LinkedHashSet<String> out = new LinkedHashSet<>();
        for (String item : input) {
            if (item != null && !item.isBlank()) {
                out.add(item.trim().toLowerCase(Locale.ROOT));
            }
        }
        return out.isEmpty() ? Set.of() : Collections.unmodifiableSet(out);
    }

    private static Set<String> normalizeUpper(Collection<String> input) {
        if (input == null || input.isEmpty()) {
            return Set.of();
        }
        LinkedHashSet<String> out = new LinkedHashSet<>();
        for (String item : input) {
            if (item != null && !item.isBlank()) {
                out.add(item.trim().toUpperCase(Locale.ROOT));
            }
        }
        return out.isEmpty() ? Set.of() : Collections.unmodifiableSet(out);
    }
}
