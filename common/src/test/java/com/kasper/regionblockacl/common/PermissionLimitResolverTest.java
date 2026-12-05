package com.kasper.regionblockacl.common;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.kasper.regionblockacl.common.limit.PermissionLimitResolver;
import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("PermissionLimitResolver")
final class PermissionLimitResolverTest {

    @Test
    void multiNodeMaxResolutionPicksHighestPositiveLimitCaseInsensitively() {
        Map<String, Boolean> perms = new LinkedHashMap<>();
        perms.put("regionblockacl.use", true);
        perms.put("regionblockacl.limit.5", true);
        perms.put("regionblockacl.limit.40", true);
        perms.put("RegionBlockACL.Limit.18", true);
        perms.put("regionblockacl.limit.100", false);

        assertEquals(40, PermissionLimitResolver.resolve(perms, false, 25));
        assertTrue(PermissionLimitResolver.hasFeatureAccess(perms, false));
        assertFalse(PermissionLimitResolver.hasBypass(perms, false));
    }

    @Test
    void explicitLimitOverridesHigherDefaultLimit() {
        Map<String, Boolean> perms = Map.of(
                "regionblockacl.use", true,
                "regionblockacl.limit.8", true
        );
        assertEquals(8, PermissionLimitResolver.resolve(perms, false, 25));
    }

    @Test
    void bypassAdminAndOpResolveToUnlimitedValue() {
        Map<String, Boolean> bypass = Map.of("regionblockacl.bypass", true);
        assertTrue(PermissionLimitResolver.hasBypass(bypass, false));
        assertTrue(PermissionLimitResolver.hasFeatureAccess(bypass, false));
        assertEquals(PermissionLimitResolver.DEFAULT_UNLIMITED_VALUE,
                PermissionLimitResolver.resolve(bypass, false, 25));
        assertEquals(500_000, PermissionLimitResolver.resolve(bypass, false, 25, 500_000));

        Map<String, Boolean> admin = Map.of("REGIONBLOCKACL.ADMIN", true);
        assertTrue(PermissionLimitResolver.hasBypass(admin, false));
        assertTrue(PermissionLimitResolver.hasFeatureAccess(admin, false));
        assertEquals(PermissionLimitResolver.DEFAULT_UNLIMITED_VALUE,
                PermissionLimitResolver.resolve(admin, false, 25));

        // Op bypasses even when permissions map is null or regionblockacl.use is explicitly negated
        assertTrue(PermissionLimitResolver.hasBypass(null, true));
        assertTrue(PermissionLimitResolver.hasFeatureAccess(null, true));
        assertEquals(PermissionLimitResolver.DEFAULT_UNLIMITED_VALUE,
                PermissionLimitResolver.resolve(null, true, 25));
        assertEquals(123_456, PermissionLimitResolver.resolve(
                Map.of("regionblockacl.use", false), true, 25, 123_456));

        // Non-positive unlimitedValue is safely clamped to 1
        assertEquals(1, PermissionLimitResolver.resolve(bypass, false, 25, 0));
        assertEquals(1, PermissionLimitResolver.resolve(bypass, false, 25, -50));
    }

    @Test
    void unlimitedNodeGrantsUnlimitedWithoutBypassFlag() {
        Map<String, Boolean> perms = Map.of("regionblockacl.limit.unlimited", true);
        assertFalse(PermissionLimitResolver.hasBypass(perms, false));
        assertTrue(PermissionLimitResolver.hasFeatureAccess(perms, false));
        assertEquals(PermissionLimitResolver.DEFAULT_UNLIMITED_VALUE,
                PermissionLimitResolver.resolve(perms, false, 25));
        assertEquals(777_777, PermissionLimitResolver.resolve(perms, false, 25, 777_777));

        // Negated unlimited falls back to explicit numeric limit or default
        Map<String, Boolean> negatedUnlimited = Map.of(
                "regionblockacl.use", true,
                "regionblockacl.limit.unlimited", false,
                "regionblockacl.limit.12", true
        );
        assertEquals(12, PermissionLimitResolver.resolve(negatedUnlimited, false, 25));
    }

    @Test
    void defaultFallbackWithUsePermission() {
        Map<String, Boolean> perms = Map.of("regionblockacl.use", true);
        assertTrue(PermissionLimitResolver.hasFeatureAccess(perms, false));
        assertFalse(PermissionLimitResolver.hasBypass(perms, false));
        assertEquals(25, PermissionLimitResolver.resolve(perms, false, 25));
        assertEquals(0, PermissionLimitResolver.resolve(perms, false, -10));
    }

    @Test
    void negatedUsePermissionRevokesLimitAndUnlimitedNodesUnlessBypassed() {
        Map<String, Boolean> revoked = Map.of(
                "regionblockacl.use", false,
                "regionblockacl.limit.50", true,
                "regionblockacl.limit.unlimited", true
        );
        assertFalse(PermissionLimitResolver.hasFeatureAccess(revoked, false));
        assertEquals(0, PermissionLimitResolver.resolve(revoked, false, 25));

        Map<String, Boolean> revokedWithBypass = Map.of(
                "regionblockacl.use", false,
                "regionblockacl.bypass", true
        );
        assertTrue(PermissionLimitResolver.hasFeatureAccess(revokedWithBypass, false));
        assertEquals(PermissionLimitResolver.DEFAULT_UNLIMITED_VALUE,
                PermissionLimitResolver.resolve(revokedWithBypass, false, 25));
    }

    @Test
    void invalidNegativeAndZeroLimitNodesAreIgnoredSafely() {
        Map<String, Boolean> invalidNodes = new LinkedHashMap<>();
        invalidNodes.put("regionblockacl.limit.", true);
        invalidNodes.put("regionblockacl.limit.abc", true);
        invalidNodes.put("regionblockacl.limit.-15", true);
        invalidNodes.put("regionblockacl.limit.0", true);
        invalidNodes.put("regionblockacl.limit.999999999999999999999", true);
        invalidNodes.put("other.plugin.limit.99", true);

        // Without regionblockacl.use, invalid/zero/negative nodes grant no access
        assertFalse(PermissionLimitResolver.hasFeatureAccess(invalidNodes, false));
        assertEquals(0, PermissionLimitResolver.resolve(invalidNodes, false, 25));

        // With regionblockacl.use, falls back cleanly to defaultLimit
        invalidNodes.put("regionblockacl.use", true);
        assertTrue(PermissionLimitResolver.hasFeatureAccess(invalidNodes, false));
        assertEquals(25, PermissionLimitResolver.resolve(invalidNodes, false, 25));

        // Adding a valid positive node alongside invalid ones resolves the positive node
        invalidNodes.put("regionblockacl.limit.33", true);
        assertEquals(33, PermissionLimitResolver.resolve(invalidNodes, false, 25));
    }

    @Test
    void noAccessPlayerReturnsZero() {
        assertFalse(PermissionLimitResolver.hasBypass(null, false));
        assertFalse(PermissionLimitResolver.hasFeatureAccess(null, false));
        assertEquals(0, PermissionLimitResolver.resolve(null, false, 25));

        assertFalse(PermissionLimitResolver.hasBypass(Map.of(), false));
        assertFalse(PermissionLimitResolver.hasFeatureAccess(Map.of(), false));
        assertEquals(0, PermissionLimitResolver.resolve(Map.of(), false, 25));

        Map<String, Boolean> unrelated = Map.of("regionblockacl.flags", true, "minecraft.command.help", true);
        assertFalse(PermissionLimitResolver.hasFeatureAccess(unrelated, false));
        assertEquals(0, PermissionLimitResolver.resolve(unrelated, false, 25));
    }
}
