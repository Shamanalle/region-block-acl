package com.kasper.regionblockacl.common;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.kasper.regionblockacl.common.acl.AccessContext;
import com.kasper.regionblockacl.common.acl.AccessDecision;
import com.kasper.regionblockacl.common.acl.AclEvaluator;
import com.kasper.regionblockacl.common.model.AccessMode;
import com.kasper.regionblockacl.common.model.BlockRule;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;

@DisplayName("AclEvaluator 4-Mode × Role Matrix & Anti-Bypass Security")
final class AclEvaluationMatrixTest {

    private static final UUID OWNER_ID = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final UUID MEMBER_ID = UUID.fromString("22222222-2222-2222-2222-222222222222");
    private static final UUID TRUSTED_GUEST_ID = UUID.fromString("33333333-3333-3333-3333-333333333333");
    private static final UUID TRUSTED_MEMBER_ID = UUID.fromString("44444444-4444-4444-4444-444444444444");
    private static final UUID GUEST_ID = UUID.fromString("55555555-5555-5555-5555-555555555555");
    private static final UUID ADMIN_ID = UUID.fromString("99999999-9999-9999-9999-999999999999");

    private enum Role {
        ADMIN_BYPASS,
        OWNER,
        MEMBER,
        WHITELISTED_MEMBER,
        WHITELISTED_GUEST,
        GUEST
    }

    private static BlockRule rule(AccessMode mode) {
        return new BlockRule(
                "world",
                "base",
                10,
                64,
                -20,
                mode,
                "CHEST",
                OWNER_ID,
                1_700_000_000_000L,
                Set.of(TRUSTED_GUEST_ID, TRUSTED_MEMBER_ID)
        );
    }

    private static AccessContext.Builder ctxFor(Role role) {
        return switch (role) {
            case ADMIN_BYPASS -> AccessContext.builder().playerId(ADMIN_ID).adminBypass(true);
            case OWNER -> AccessContext.builder().playerId(OWNER_ID).regionOwner(true);
            case MEMBER -> AccessContext.builder().playerId(MEMBER_ID).regionMember(true);
            case WHITELISTED_MEMBER -> AccessContext.builder().playerId(TRUSTED_MEMBER_ID).regionMember(true);
            case WHITELISTED_GUEST -> AccessContext.builder().playerId(TRUSTED_GUEST_ID);
            case GUEST -> AccessContext.builder().playerId(GUEST_ID);
        };
    }

    @Nested
    @DisplayName("AccessMode & BlockRule model invariants")
    final class ModelTests {

        @Test
        void accessModeCycleAndParsing() {
            assertEquals(AccessMode.DENY_GUESTS, AccessMode.ALLOW_ALL.nextInCycle());
            assertEquals(AccessMode.OWNER_ONLY, AccessMode.DENY_GUESTS.nextInCycle());
            assertEquals(AccessMode.WHITELIST, AccessMode.OWNER_ONLY.nextInCycle());
            assertNull(AccessMode.WHITELIST.nextInCycle());

            assertEquals("allow-all", AccessMode.ALLOW_ALL.langKey());
            assertEquals("deny-guests", AccessMode.DENY_GUESTS.langKey());
            assertEquals("owner-only", AccessMode.OWNER_ONLY.langKey());
            assertEquals("whitelist", AccessMode.WHITELIST.langKey());

            assertEquals(AccessMode.ALLOW_ALL, AccessMode.fromName("allow-all"));
            assertEquals(AccessMode.DENY_GUESTS, AccessMode.fromName("DENY_GUESTS"));
            assertEquals(AccessMode.OWNER_ONLY, AccessMode.fromName(" owner-only "));
            assertEquals(AccessMode.WHITELIST, AccessMode.fromName("Whitelist"));
            assertNull(AccessMode.fromName(null));
            assertNull(AccessMode.fromName("   "));
            assertNull(AccessMode.fromName("INVALID_MODE"));
        }

        @Test
        void blockRuleImmutabilityAndTransformers() {
            BlockRule base = new BlockRule(
                    "World_One", "My_Plot", 1, 64, 2,
                    AccessMode.OWNER_ONLY, "copper_chest", OWNER_ID, 100L
            );
            assertEquals("world_one", base.world());
            assertEquals("my_plot", base.regionId());
            assertEquals("world_one:my_plot", base.regionKey());
            assertEquals("COPPER_CHEST", base.materialName());
            assertTrue(base.trustedPlayers().isEmpty());

            BlockRule withTrust = base.withMode(AccessMode.WHITELIST, ADMIN_ID, 200L)
                    .withAddedTrust(TRUSTED_GUEST_ID, 250L)
                    .withMaterial("oxidized_copper_chest");
            assertEquals(AccessMode.WHITELIST, withTrust.mode());
            assertEquals("OXIDIZED_COPPER_CHEST", withTrust.materialName());
            assertTrue(withTrust.isTrusted(TRUSTED_GUEST_ID));
            assertFalse(withTrust.isTrusted(null));
            assertThrows(UnsupportedOperationException.class, () -> withTrust.trustedPlayers().add(GUEST_ID));

            BlockRule replacedTrust = withTrust.withTrustedPlayers(List.of(MEMBER_ID, GUEST_ID), 300L);
            assertEquals(Set.of(MEMBER_ID, GUEST_ID), replacedTrust.trustedPlayers());

            BlockRule removed = replacedTrust.withRemovedTrust(MEMBER_ID, 350L);
            assertEquals(Set.of(GUEST_ID), removed.trustedPlayers());
            assertEquals(removed, removed.withRemovedTrust(TRUSTED_GUEST_ID, 360L));

            BlockRule rekeyed = removed.rekeyed("World_Two", 5, 70, 9, "WAXED_COPPER_CHEST", 400L);
            assertEquals("world_two", rekeyed.world());
            assertEquals(5, rekeyed.x());
            assertEquals(70, rekeyed.y());
            assertEquals(9, rekeyed.z());
            assertEquals(Set.of(GUEST_ID), rekeyed.trustedPlayers());
        }
    }

    @Nested
    @DisplayName("Exhaustive 4-Mode × Role baseline evaluation")
    final class MatrixTests {

        static Stream<Arguments> baselineUseMatrix() {
            return Stream.of(
                    // ALLOW_ALL
                    Arguments.of(AccessMode.ALLOW_ALL, Role.ADMIN_BYPASS, AccessDecision.ALLOW, Boolean.TRUE),
                    Arguments.of(AccessMode.ALLOW_ALL, Role.OWNER, AccessDecision.ALLOW, Boolean.TRUE),
                    Arguments.of(AccessMode.ALLOW_ALL, Role.MEMBER, AccessDecision.ALLOW, Boolean.TRUE),
                    Arguments.of(AccessMode.ALLOW_ALL, Role.WHITELISTED_MEMBER, AccessDecision.ALLOW, Boolean.TRUE),
                    Arguments.of(AccessMode.ALLOW_ALL, Role.WHITELISTED_GUEST, AccessDecision.ALLOW, Boolean.TRUE),
                    Arguments.of(AccessMode.ALLOW_ALL, Role.GUEST, AccessDecision.ALLOW, Boolean.TRUE),
                    // DENY_GUESTS
                    Arguments.of(AccessMode.DENY_GUESTS, Role.ADMIN_BYPASS, AccessDecision.ALLOW, Boolean.TRUE),
                    Arguments.of(AccessMode.DENY_GUESTS, Role.OWNER, AccessDecision.PASS, Boolean.TRUE),
                    Arguments.of(AccessMode.DENY_GUESTS, Role.MEMBER, AccessDecision.PASS, Boolean.TRUE),
                    Arguments.of(AccessMode.DENY_GUESTS, Role.WHITELISTED_MEMBER, AccessDecision.PASS, Boolean.TRUE),
                    Arguments.of(AccessMode.DENY_GUESTS, Role.WHITELISTED_GUEST, AccessDecision.DENY, Boolean.FALSE),
                    Arguments.of(AccessMode.DENY_GUESTS, Role.GUEST, AccessDecision.DENY, Boolean.FALSE),
                    // OWNER_ONLY
                    Arguments.of(AccessMode.OWNER_ONLY, Role.ADMIN_BYPASS, AccessDecision.ALLOW, Boolean.TRUE),
                    Arguments.of(AccessMode.OWNER_ONLY, Role.OWNER, AccessDecision.PASS, Boolean.TRUE),
                    Arguments.of(AccessMode.OWNER_ONLY, Role.MEMBER, AccessDecision.DENY, Boolean.FALSE),
                    Arguments.of(AccessMode.OWNER_ONLY, Role.WHITELISTED_MEMBER, AccessDecision.DENY, Boolean.FALSE),
                    Arguments.of(AccessMode.OWNER_ONLY, Role.WHITELISTED_GUEST, AccessDecision.DENY, Boolean.FALSE),
                    Arguments.of(AccessMode.OWNER_ONLY, Role.GUEST, AccessDecision.DENY, Boolean.FALSE),
                    // WHITELIST
                    Arguments.of(AccessMode.WHITELIST, Role.ADMIN_BYPASS, AccessDecision.ALLOW, Boolean.TRUE),
                    Arguments.of(AccessMode.WHITELIST, Role.OWNER, AccessDecision.PASS, Boolean.TRUE),
                    Arguments.of(AccessMode.WHITELIST, Role.MEMBER, AccessDecision.DENY, Boolean.FALSE),
                    Arguments.of(AccessMode.WHITELIST, Role.WHITELISTED_MEMBER, AccessDecision.ALLOW, Boolean.TRUE),
                    Arguments.of(AccessMode.WHITELIST, Role.WHITELISTED_GUEST, AccessDecision.ALLOW, Boolean.TRUE),
                    Arguments.of(AccessMode.WHITELIST, Role.GUEST, AccessDecision.DENY, Boolean.FALSE)
            );
        }

        @ParameterizedTest(name = "{0} × {1} -> use={2}, explicit={3}")
        @MethodSource("baselineUseMatrix")
        void evaluateUseAndExplicitAccessMatrix(
                AccessMode mode,
                Role role,
                AccessDecision expectedDecision,
                Boolean expectedExplicit
        ) {
            BlockRule r = rule(mode);
            AccessContext ctx = ctxFor(role).build();
            assertEquals(expectedDecision, AclEvaluator.evaluateUse(r, ctx));
            assertEquals(expectedExplicit, AclEvaluator.evaluateExplicitAccess(r, ctx));
        }

        @Test
        void nullRuleAndNullContextSafety() {
            AccessContext guest = ctxFor(Role.GUEST).build();
            assertEquals(AccessDecision.PASS, AclEvaluator.evaluateUse(null, guest));
            assertNull(AclEvaluator.evaluateExplicitAccess(null, guest));

            BlockRule r = rule(AccessMode.ALLOW_ALL);
            assertEquals(AccessDecision.DENY, AclEvaluator.evaluateUse(r, null));
            assertEquals(Boolean.FALSE, AclEvaluator.evaluateExplicitAccess(r, null));
        }
    }

    @Nested
    @DisplayName("Foreign higher-priority region, lectern book theft, and sneak-right-click")
    final class InteractionEdgeCaseTests {

        @Test
        void higherPriorityForeignRegionBlocksOverrideForGuests() {
            BlockRule allowAll = rule(AccessMode.ALLOW_ALL);
            BlockRule whitelist = rule(AccessMode.WHITELIST);

            // Non-members must PASS (defer to higher-priority foreign region) instead of ALLOW
            AccessContext guestForeign = ctxFor(Role.GUEST).foreignHigherPriorityRegion(true).build();
            AccessContext whitelistedGuestForeign = ctxFor(Role.WHITELISTED_GUEST)
                    .foreignHigherPriorityRegion(true).build();

            assertEquals(AccessDecision.PASS, AclEvaluator.evaluateUse(allowAll, guestForeign));
            assertEquals(Boolean.FALSE, AclEvaluator.evaluateExplicitAccess(allowAll, guestForeign));

            assertEquals(AccessDecision.PASS, AclEvaluator.evaluateUse(whitelist, whitelistedGuestForeign));
            assertEquals(Boolean.FALSE, AclEvaluator.evaluateExplicitAccess(whitelist, whitelistedGuestForeign));
            assertEquals(AccessDecision.DENY, AclEvaluator.evaluateUse(whitelist, guestForeign));

            // Members, owners, and admin bypass remain allowed inside their own membership
            AccessContext memberForeign = ctxFor(Role.MEMBER).foreignHigherPriorityRegion(true).build();
            AccessContext trustedMemberForeign = ctxFor(Role.WHITELISTED_MEMBER)
                    .foreignHigherPriorityRegion(true).build();
            AccessContext ownerForeign = ctxFor(Role.OWNER).foreignHigherPriorityRegion(true).build();
            AccessContext adminForeign = ctxFor(Role.ADMIN_BYPASS).foreignHigherPriorityRegion(true).build();

            assertEquals(AccessDecision.ALLOW, AclEvaluator.evaluateUse(allowAll, memberForeign));
            assertEquals(Boolean.TRUE, AclEvaluator.evaluateExplicitAccess(allowAll, memberForeign));
            assertEquals(AccessDecision.ALLOW, AclEvaluator.evaluateUse(whitelist, trustedMemberForeign));
            assertEquals(Boolean.TRUE, AclEvaluator.evaluateExplicitAccess(whitelist, trustedMemberForeign));
            assertEquals(AccessDecision.PASS, AclEvaluator.evaluateUse(whitelist, ownerForeign));
            assertEquals(Boolean.TRUE, AclEvaluator.evaluateExplicitAccess(whitelist, ownerForeign));
            assertEquals(AccessDecision.ALLOW, AclEvaluator.evaluateUse(allowAll, adminForeign));
            assertEquals(AccessDecision.ALLOW, AclEvaluator.evaluateUse(whitelist, adminForeign));
        }

        @Test
        void lecternBookTheftProtectionOnAllowAllAndWhitelist() {
            BlockRule allowAll = rule(AccessMode.ALLOW_ALL);
            BlockRule whitelist = rule(AccessMode.WHITELIST);

            // With protection enabled (default), guests and whitelisted guests cannot steal lectern books
            AccessContext guestTake = ctxFor(Role.GUEST).lecternBookTake(true).protectLecternBooks(true).build();
            AccessContext trustedGuestTake = ctxFor(Role.WHITELISTED_GUEST)
                    .lecternBookTake(true).protectLecternBooks(true).build();

            assertEquals(AccessDecision.DENY, AclEvaluator.evaluateUse(allowAll, guestTake));
            assertEquals(AccessDecision.DENY, AclEvaluator.evaluateUse(allowAll, trustedGuestTake));
            assertEquals(AccessDecision.DENY, AclEvaluator.evaluateUse(whitelist, trustedGuestTake));
            assertEquals(AccessDecision.DENY, AclEvaluator.evaluateUse(whitelist, guestTake));

            // Lectern book theft denial takes precedence even if sneaking right-click is also true
            AccessContext sneakyGuestTake = ctxFor(Role.GUEST)
                    .lecternBookTake(true).sneakingRightClick(true).protectLecternBooks(true).build();
            assertEquals(AccessDecision.DENY, AclEvaluator.evaluateUse(allowAll, sneakyGuestTake));

            // Members, owners, and admin bypass may take books normally
            AccessContext memberTake = ctxFor(Role.MEMBER).lecternBookTake(true).protectLecternBooks(true).build();
            AccessContext trustedMemberTake = ctxFor(Role.WHITELISTED_MEMBER)
                    .lecternBookTake(true).protectLecternBooks(true).build();
            AccessContext ownerTake = ctxFor(Role.OWNER).lecternBookTake(true).protectLecternBooks(true).build();
            AccessContext adminTake = ctxFor(Role.ADMIN_BYPASS).lecternBookTake(true).protectLecternBooks(true).build();

            assertEquals(AccessDecision.ALLOW, AclEvaluator.evaluateUse(allowAll, memberTake));
            assertEquals(AccessDecision.ALLOW, AclEvaluator.evaluateUse(whitelist, trustedMemberTake));
            assertEquals(AccessDecision.PASS, AclEvaluator.evaluateUse(whitelist, ownerTake));
            assertEquals(AccessDecision.ALLOW, AclEvaluator.evaluateUse(allowAll, adminTake));
            assertEquals(AccessDecision.ALLOW, AclEvaluator.evaluateUse(whitelist, adminTake));

            // When server disables protect-lectern-books-from-guests, guests can take books on ALLOW_ALL/WHITELIST
            AccessContext guestTakeUnprotected = ctxFor(Role.GUEST)
                    .lecternBookTake(true).protectLecternBooks(false).build();
            AccessContext trustedTakeUnprotected = ctxFor(Role.WHITELISTED_GUEST)
                    .lecternBookTake(true).protectLecternBooks(false).build();
            assertEquals(AccessDecision.ALLOW, AclEvaluator.evaluateUse(allowAll, guestTakeUnprotected));
            assertEquals(AccessDecision.ALLOW, AclEvaluator.evaluateUse(whitelist, trustedTakeUnprotected));
        }

        @Test
        void sneakRightClickPassThroughRules() {
            BlockRule allowAll = rule(AccessMode.ALLOW_ALL);
            BlockRule whitelist = rule(AccessMode.WHITELIST);
            BlockRule denyGuests = rule(AccessMode.DENY_GUESTS);
            BlockRule ownerOnly = rule(AccessMode.OWNER_ONLY);

            // On ALLOW_ALL, sneak-right-click passes through for non-admin players (lets players place blocks against it)
            assertEquals(AccessDecision.PASS, AclEvaluator.evaluateUse(
                    allowAll, ctxFor(Role.GUEST).sneakingRightClick(true).build()));
            assertEquals(AccessDecision.PASS, AclEvaluator.evaluateUse(
                    allowAll, ctxFor(Role.MEMBER).sneakingRightClick(true).build()));
            assertEquals(AccessDecision.PASS, AclEvaluator.evaluateUse(
                    allowAll, ctxFor(Role.OWNER).sneakingRightClick(true).build()));
            assertEquals(AccessDecision.ALLOW, AclEvaluator.evaluateUse(
                    allowAll, ctxFor(Role.ADMIN_BYPASS).sneakingRightClick(true).build()));

            // On WHITELIST, sneak-right-click passes through for whitelisted non-members, stays ALLOW for whitelisted members,
            // and remains DENY for untrusted players
            assertEquals(AccessDecision.PASS, AclEvaluator.evaluateUse(
                    whitelist, ctxFor(Role.WHITELISTED_GUEST).sneakingRightClick(true).build()));
            assertEquals(AccessDecision.ALLOW, AclEvaluator.evaluateUse(
                    whitelist, ctxFor(Role.WHITELISTED_MEMBER).sneakingRightClick(true).build()));
            assertEquals(AccessDecision.DENY, AclEvaluator.evaluateUse(
                    whitelist, ctxFor(Role.GUEST).sneakingRightClick(true).build()));
            assertEquals(AccessDecision.DENY, AclEvaluator.evaluateUse(
                    whitelist, ctxFor(Role.MEMBER).sneakingRightClick(true).build()));

            // DENY_GUESTS and OWNER_ONLY never weaken under sneak-right-click
            assertEquals(AccessDecision.DENY, AclEvaluator.evaluateUse(
                    denyGuests, ctxFor(Role.GUEST).sneakingRightClick(true).build()));
            assertEquals(AccessDecision.DENY, AclEvaluator.evaluateUse(
                    ownerOnly, ctxFor(Role.MEMBER).sneakingRightClick(true).build()));
        }
    }

    @Nested
    @DisplayName("Anti-bypass physical protection (break, hoppers, explosions, liquids, pistons, attach)")
    final class AntiBypassProtectionTests {

        @Test
        void ownerLockedModeDetection() {
            assertFalse(AclEvaluator.isOwnerLockedMode(null));
            assertFalse(AclEvaluator.isOwnerLockedMode(AccessMode.ALLOW_ALL));
            assertFalse(AclEvaluator.isOwnerLockedMode(AccessMode.DENY_GUESTS));
            assertTrue(AclEvaluator.isOwnerLockedMode(AccessMode.OWNER_ONLY));
            assertTrue(AclEvaluator.isOwnerLockedMode(AccessMode.WHITELIST));
        }

        @Test
        void blockBreakAndSupportBreakProtection() {
            assertTrue(AclEvaluator.canBreakBlock(null, false, false));

            for (AccessMode locked : List.of(AccessMode.OWNER_ONLY, AccessMode.WHITELIST)) {
                BlockRule r = rule(locked);
                assertFalse(AclEvaluator.canBreakBlock(r, false, false), locked + " blocks non-owner break");
                assertTrue(AclEvaluator.canBreakBlock(r, false, true), locked + " allows owner break");
                assertTrue(AclEvaluator.canBreakBlock(r, true, false), locked + " allows admin bypass break");
            }

            for (AccessMode unlocked : List.of(AccessMode.ALLOW_ALL, AccessMode.DENY_GUESTS)) {
                BlockRule r = rule(unlocked);
                assertTrue(AclEvaluator.canBreakBlock(r, false, false));
                assertTrue(AclEvaluator.canBreakBlock(r, false, true));
            }
        }

        @Test
        void hopperAndHopperMinecartMoveAndPlaceProtection() {
            assertFalse(AclEvaluator.isProtectedFromHopperMove(null, false));
            assertFalse(AclEvaluator.isProtectedFromHopperMove(null, true));

            // ALLOW_ALL: not hopper-locked
            assertFalse(AclEvaluator.isProtectedFromHopperMove(rule(AccessMode.ALLOW_ALL), false));
            assertFalse(AclEvaluator.isProtectedFromHopperMove(rule(AccessMode.ALLOW_ALL), true));

            // DENY_GUESTS: blocks hopper minecarts, allows owner/region static hoppers
            assertFalse(AclEvaluator.isProtectedFromHopperMove(rule(AccessMode.DENY_GUESTS), false));
            assertTrue(AclEvaluator.isProtectedFromHopperMove(rule(AccessMode.DENY_GUESTS), true));

            // OWNER_ONLY & WHITELIST: blocks BOTH regular hoppers AND hopper minecarts
            for (AccessMode locked : List.of(AccessMode.OWNER_ONLY, AccessMode.WHITELIST)) {
                assertTrue(AclEvaluator.isProtectedFromHopperMove(rule(locked), false));
                assertTrue(AclEvaluator.isProtectedFromHopperMove(rule(locked), true));

                // Hopper placement under/into block blocked for non-owners, permitted for owner/admin
                assertTrue(AclEvaluator.isProtectedFromHopperPlace(rule(locked), false, false));
                assertFalse(AclEvaluator.isProtectedFromHopperPlace(rule(locked), false, true));
                assertFalse(AclEvaluator.isProtectedFromHopperPlace(rule(locked), true, false));
            }

            assertFalse(AclEvaluator.isProtectedFromHopperPlace(null, false, false));
            assertFalse(AclEvaluator.isProtectedFromHopperPlace(rule(AccessMode.ALLOW_ALL), false, false));
            assertFalse(AclEvaluator.isProtectedFromHopperPlace(rule(AccessMode.DENY_GUESTS), false, false));
        }

        @Test
        void explosionLiquidAndPistonProtection() {
            assertFalse(AclEvaluator.isProtectedFromExplosionOrLiquid(null));
            assertFalse(AclEvaluator.isProtectedFromExplosionOrLiquid(rule(AccessMode.ALLOW_ALL)));
            assertFalse(AclEvaluator.isProtectedFromExplosionOrLiquid(rule(AccessMode.DENY_GUESTS)));
            assertTrue(AclEvaluator.isProtectedFromExplosionOrLiquid(rule(AccessMode.OWNER_ONLY)));
            assertTrue(AclEvaluator.isProtectedFromExplosionOrLiquid(rule(AccessMode.WHITELIST)));

            assertFalse(AclEvaluator.isProtectedFromPiston(null));
            for (AccessMode mode : AccessMode.values()) {
                assertTrue(AclEvaluator.isProtectedFromPiston(rule(mode)),
                        "Every ruled block must be protected from piston push/pull: " + mode);
            }
        }

        @ParameterizedTest
        @EnumSource(AccessMode.class)
        void crossRegionAdjacentAttachmentIsBlockedForNonAdminsAcrossAllModes(AccessMode mode) {
            BlockRule neighbor = rule(mode);
            // Even the region owner cannot expand a ruled chest/door outside its owning region
            assertFalse(AclEvaluator.canAttachAdjacentBlock(neighbor, false, true, true, false));
            // Admin bypass can always attach
            assertTrue(AclEvaluator.canAttachAdjacentBlock(neighbor, true, false, false, false));
        }

        @Test
        void adjacentChestAndDoorAttachmentMatrixInsideRegion() {
            assertTrue(AclEvaluator.canAttachAdjacentBlock(null, false, false, false, false));

            // OWNER_ONLY & WHITELIST: only owner (inside region) or admin bypass may attach
            for (AccessMode locked : List.of(AccessMode.OWNER_ONLY, AccessMode.WHITELIST)) {
                BlockRule neighbor = rule(locked);
                assertFalse(AclEvaluator.canAttachAdjacentBlock(neighbor, false, false, false, true));
                assertFalse(AclEvaluator.canAttachAdjacentBlock(neighbor, false, false, true, true));
                assertTrue(AclEvaluator.canAttachAdjacentBlock(neighbor, false, true, false, true));
            }

            // DENY_GUESTS: members and owners inside region may attach; guests cannot
            BlockRule denyGuests = rule(AccessMode.DENY_GUESTS);
            assertFalse(AclEvaluator.canAttachAdjacentBlock(denyGuests, false, false, false, true));
            assertTrue(AclEvaluator.canAttachAdjacentBlock(denyGuests, false, false, true, true));
            assertTrue(AclEvaluator.canAttachAdjacentBlock(denyGuests, false, true, false, true));

            // ALLOW_ALL: allowed inside the rule's region (WorldGuard handles build perms), blocked across boundary
            BlockRule allowAll = rule(AccessMode.ALLOW_ALL);
            assertTrue(AclEvaluator.canAttachAdjacentBlock(allowAll, false, false, false, true));
            assertFalse(AclEvaluator.canAttachAdjacentBlock(allowAll, false, true, true, false));
        }
    }
}
