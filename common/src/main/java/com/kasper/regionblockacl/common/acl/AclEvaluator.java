package com.kasper.regionblockacl.common.acl;

import com.kasper.regionblockacl.common.model.AccessMode;
import com.kasper.regionblockacl.common.model.BlockRule;

/**
 * Pure-Java 4-mode access control and anti-bypass policy evaluator.
 */
public final class AclEvaluator {

    private AclEvaluator() {
    }

    /**
     * Returns whether the given access mode applies owner-level physical lock protection
     * (block break, support break, hoppers, minecarts, adjacent attach, explosions, liquids).
     */
    public static boolean isOwnerLockedMode(AccessMode mode) {
        return mode == AccessMode.OWNER_ONLY || mode == AccessMode.WHITELIST;
    }

    /**
     * Evaluates an interactive block-use event against a rule.
     */
    public static AccessDecision evaluateUse(BlockRule rule, AccessContext ctx) {
        if (rule == null) {
            return AccessDecision.PASS;
        }
        if (ctx == null) {
            return AccessDecision.DENY;
        }
        if (ctx.adminBypass()) {
            return AccessDecision.ALLOW;
        }

        boolean isOwner = ctx.regionOwner();
        boolean isMember = ctx.isMemberOrOwner();

        return switch (rule.mode()) {
            case OWNER_ONLY -> isOwner ? AccessDecision.PASS : AccessDecision.DENY;
            case DENY_GUESTS -> isMember ? AccessDecision.PASS : AccessDecision.DENY;
            case ALLOW_ALL -> {
                if (ctx.lecternBookTake() && ctx.protectLecternBooks() && !isMember) {
                    yield AccessDecision.DENY;
                }
                if (ctx.sneakingRightClick()) {
                    yield AccessDecision.PASS;
                }
                if (!isMember && ctx.foreignHigherPriorityRegion()) {
                    yield AccessDecision.PASS;
                }
                yield AccessDecision.ALLOW;
            }
            case WHITELIST -> {
                if (isOwner) {
                    yield AccessDecision.PASS;
                }
                if (!rule.isTrusted(ctx.playerId())) {
                    yield AccessDecision.DENY;
                }
                if (ctx.lecternBookTake() && ctx.protectLecternBooks() && !isMember) {
                    yield AccessDecision.DENY;
                }
                if (ctx.sneakingRightClick() && !isMember) {
                    yield AccessDecision.PASS;
                }
                if (!isMember && ctx.foreignHigherPriorityRegion()) {
                    yield AccessDecision.PASS;
                }
                yield AccessDecision.ALLOW;
            }
        };
    }

    /**
     * Evaluates explicit API access query for a player and rule.
     *
     * @return {@code Boolean.TRUE} if explicitly allowed, {@code Boolean.FALSE} if denied, or {@code null} if no rule.
     */
    public static Boolean evaluateExplicitAccess(BlockRule rule, AccessContext ctx) {
        if (rule == null) {
            return null;
        }
        if (ctx == null) {
            return Boolean.FALSE;
        }
        if (ctx.adminBypass()) {
            return Boolean.TRUE;
        }
        boolean isOwner = ctx.regionOwner();
        boolean isMember = ctx.isMemberOrOwner();

        return switch (rule.mode()) {
            case OWNER_ONLY -> isOwner;
            case DENY_GUESTS -> isMember;
            case ALLOW_ALL -> isMember || !ctx.foreignHigherPriorityRegion();
            case WHITELIST -> isOwner
                    || (rule.isTrusted(ctx.playerId()) && (isMember || !ctx.foreignHigherPriorityRegion()));
        };
    }

    /**
     * Checks whether a player may break a ruled block (or its physical supporting block).
     */
    public static boolean canBreakBlock(BlockRule rule, boolean adminBypass, boolean regionOwner) {
        if (rule == null || adminBypass || regionOwner) {
            return true;
        }
        return !isOwnerLockedMode(rule.mode());
    }

    /**
     * Checks whether automated inventory transfers (hoppers / hopper minecarts) touching the block must be cancelled.
     */
    public static boolean isProtectedFromHopperMove(BlockRule rule, boolean involvesMinecart) {
        if (rule == null) {
            return false;
        }
        if (isOwnerLockedMode(rule.mode())) {
            return true;
        }
        return involvesMinecart && rule.mode() == AccessMode.DENY_GUESTS;
    }

    /**
     * Checks whether placing a hopper beneath or pointing into a ruled block must be denied.
     */
    public static boolean isProtectedFromHopperPlace(BlockRule rule, boolean adminBypass, boolean regionOwner) {
        if (rule == null || adminBypass || regionOwner) {
            return false;
        }
        return isOwnerLockedMode(rule.mode());
    }

    /**
     * Checks whether explosions and liquid flow/buckets must be blocked from affecting the ruled block.
     */
    public static boolean isProtectedFromExplosionOrLiquid(BlockRule rule) {
        return rule != null && isOwnerLockedMode(rule.mode());
    }

    /**
     * Checks whether pistons are blocked from pushing or retracting the ruled block.
     */
    public static boolean isProtectedFromPiston(BlockRule rule) {
        return rule != null;
    }

    /**
     * Checks whether placing an adjacent chest or door next to an existing ruled block is permitted.
     */
    public static boolean canAttachAdjacentBlock(
            BlockRule neighborRule,
            boolean adminBypass,
            boolean regionOwner,
            boolean regionMember,
            boolean placedInsideRuleRegion
    ) {
        if (neighborRule == null || adminBypass) {
            return true;
        }
        if (isOwnerLockedMode(neighborRule.mode()) && !regionOwner) {
            return false;
        }
        if (neighborRule.mode() == AccessMode.DENY_GUESTS && !(regionOwner || regionMember)) {
            return false;
        }
        return placedInsideRuleRegion;
    }
}
