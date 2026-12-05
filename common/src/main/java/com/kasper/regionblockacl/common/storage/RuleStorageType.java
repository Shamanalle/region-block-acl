package com.kasper.regionblockacl.common.storage;

import java.util.Locale;

/**
 * Supported persistence backends for per-block ACL rules.
 */
public enum RuleStorageType {
    SQLITE,
    YAML;

    public static RuleStorageType fromName(String raw) {
        if (raw == null || raw.isBlank()) {
            return SQLITE;
        }
        String normalized = raw.trim().toUpperCase(Locale.ROOT);
        if ("YAML".equals(normalized) || "YML".equals(normalized)) {
            return YAML;
        }
        return SQLITE;
    }
}
