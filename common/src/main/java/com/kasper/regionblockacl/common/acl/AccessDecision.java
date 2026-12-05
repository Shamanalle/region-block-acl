package com.kasper.regionblockacl.common.acl;

/**
 * Tri-state result of evaluating a per-block ACL rule.
 */
public enum AccessDecision {
    /** Explicitly grant access (overrides default WorldGuard region denial). */
    ALLOW,
    /** Explicitly deny access (overrides permissive WorldGuard region flags). */
    DENY,
    /** Do not override WorldGuard or other plugins; defer to default region evaluation. */
    PASS
}
