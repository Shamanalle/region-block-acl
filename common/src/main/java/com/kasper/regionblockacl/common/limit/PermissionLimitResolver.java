package com.kasper.regionblockacl.common.limit;

import java.util.Locale;
import java.util.Map;

/**
 * Pure-Java permission resolver for {@code regionblockacl.limit.<N>}, bypass, and feature access.
 */
public final class PermissionLimitResolver {

    public static final String PERM_USE = "regionblockacl.use";
    public static final String PERM_BYPASS = "regionblockacl.bypass";
    public static final String PERM_ADMIN = "regionblockacl.admin";
    public static final String PERM_UNLIMITED = "regionblockacl.limit.unlimited";
    public static final String PERM_LIMIT_PREFIX = "regionblockacl.limit.";
    public static final int DEFAULT_UNLIMITED_VALUE = 999_999;

    private PermissionLimitResolver() {
    }

    public static boolean hasBypass(Map<String, Boolean> permissions, boolean isOp) {
        if (isOp) {
            return true;
        }
        if (permissions == null || permissions.isEmpty()) {
            return false;
        }
        return isTrue(permissions, PERM_BYPASS) || isTrue(permissions, PERM_ADMIN);
    }

    public static boolean hasFeatureAccess(Map<String, Boolean> permissions, boolean isOp) {
        if (hasBypass(permissions, isOp)) {
            return true;
        }
        if (permissions == null || permissions.isEmpty()) {
            return false;
        }
        Boolean usePerm = findPermission(permissions, PERM_USE);
        if (Boolean.FALSE.equals(usePerm)) {
            return false;
        }
        if (Boolean.TRUE.equals(usePerm) || isTrue(permissions, PERM_UNLIMITED)) {
            return true;
        }
        return highestPositiveLimit(permissions) > 0;
    }

    public static int resolve(Map<String, Boolean> permissions, boolean isOp, int defaultLimit) {
        return resolve(permissions, isOp, defaultLimit, DEFAULT_UNLIMITED_VALUE);
    }

    /**
     * Resolves the maximum number of per-block ACL rules a player may create per region.
     *
     * @param permissions map of effective permission node to granted state
     * @param isOp whether the player is a server operator
     * @param defaultLimit fallback limit when the player has {@code regionblockacl.use} without explicit limit nodes
     * @param unlimitedValue sentinel value returned for bypass/op/unlimited permissions
     * @return resolved positive block limit, or {@code 0} if the player has no access
     */
    public static int resolve(Map<String, Boolean> permissions, boolean isOp, int defaultLimit, int unlimitedValue) {
        int safeUnlimited = Math.max(1, unlimitedValue);
        if (isOp) {
            return safeUnlimited;
        }
        if (permissions == null || permissions.isEmpty()) {
            return 0;
        }
        if (isTrue(permissions, PERM_BYPASS) || isTrue(permissions, PERM_ADMIN)) {
            return safeUnlimited;
        }

        Boolean usePerm = findPermission(permissions, PERM_USE);
        if (Boolean.FALSE.equals(usePerm)) {
            return 0;
        }

        if (isTrue(permissions, PERM_UNLIMITED)) {
            return safeUnlimited;
        }

        int maxExplicit = highestPositiveLimit(permissions);
        if (maxExplicit > 0) {
            return maxExplicit;
        }

        if (Boolean.TRUE.equals(usePerm)) {
            return Math.max(0, defaultLimit);
        }
        return 0;
    }

    private static int highestPositiveLimit(Map<String, Boolean> permissions) {
        int maxExplicit = 0;
        for (Map.Entry<String, Boolean> entry : permissions.entrySet()) {
            if (!Boolean.TRUE.equals(entry.getValue()) || entry.getKey() == null) {
                continue;
            }
            String lower = entry.getKey().toLowerCase(Locale.ROOT);
            if (!lower.startsWith(PERM_LIMIT_PREFIX)) {
                continue;
            }
            String suffix = lower.substring(PERM_LIMIT_PREFIX.length());
            if (suffix.isEmpty() || "unlimited".equals(suffix)) {
                continue;
            }
            try {
                int parsed = Integer.parseInt(suffix);
                if (parsed > maxExplicit) {
                    maxExplicit = parsed;
                }
            } catch (NumberFormatException ignored) {
                // Ignore non-numeric custom suffixes under regionblockacl.limit.*
            }
        }
        return maxExplicit;
    }

    private static Boolean findPermission(Map<String, Boolean> permissions, String nodeLower) {
        Boolean exact = permissions.get(nodeLower);
        if (exact != null) {
            return exact;
        }
        for (Map.Entry<String, Boolean> entry : permissions.entrySet()) {
            if (entry.getKey() != null && entry.getKey().equalsIgnoreCase(nodeLower)) {
                return entry.getValue();
            }
        }
        return null;
    }

    private static boolean isTrue(Map<String, Boolean> permissions, String nodeLower) {
        return Boolean.TRUE.equals(findPermission(permissions, nodeLower));
    }
}
