package com.kasper.regionblockacl.common.model;

import java.util.Locale;

/**
 * Per-block access override modes evaluated on top of WorldGuard region flags.
 */
public enum AccessMode {

    ALLOW_ALL("allow-all"),
    DENY_GUESTS("deny-guests"),
    OWNER_ONLY("owner-only"),
    WHITELIST("whitelist");

    private final String langKey;

    AccessMode(String langKey) {
        this.langKey = langKey;
    }

    /**
     * Returns the lowercase hyphenated key used in localization files under {@code block.modes.<key>}.
     */
    public String langKey() {
        return langKey;
    }

    /**
     * Advances to the next mode in the interactive right-click cycle, returning {@code null} to reset to region defaults.
     */
    public AccessMode nextInCycle() {
        return switch (this) {
            case ALLOW_ALL -> DENY_GUESTS;
            case DENY_GUESTS -> OWNER_ONLY;
            case OWNER_ONLY -> WHITELIST;
            case WHITELIST -> null;
        };
    }

    /**
     * Parses a mode name case-insensitively (accepts both underscore and hyphen separators).
     */
    public static AccessMode fromName(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String normalized = raw.trim().toUpperCase(Locale.ROOT).replace('-', '_');
        for (AccessMode mode : values()) {
            if (mode.name().equals(normalized)) {
                return mode;
            }
        }
        return null;
    }
}
