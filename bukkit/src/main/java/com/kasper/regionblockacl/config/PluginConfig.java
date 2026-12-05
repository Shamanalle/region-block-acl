package com.kasper.regionblockacl.config;

import com.kasper.regionblockacl.common.policy.WorldRegionPolicy;
import com.kasper.regionblockacl.common.storage.RuleStorageType;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Strongly-typed wrapper over {@code config.yml}.
 */
public final class PluginConfig {

    private final JavaPlugin plugin;

    private String language;
    private RuleStorageType storageType;
    private String sqliteFile;
    private String yamlFile;
    private WorldRegionPolicy worldRegionPolicy;

    private int defaultLimit;
    private int unlimitedValue;
    private int maxWhitelistPerBlock;

    private int editTimeoutSeconds;
    private int highlightDurationSeconds;
    private int clearConfirmSeconds;
    private int chatInputTimeoutSeconds;
    private int maxChatTextLength;
    private long denyMessageCooldownMs;
    private double particleRadius;
    private double focusedParticleRadius;
    private boolean protectLecternBooksFromGuests;

    private String blockGuiBackCommand;
    private boolean flagsGuiEnabled;
    private String flagsGuiBackCommand;
    private String flagsGuiLockedClickCommand;

    private boolean vaultEnabled;
    private boolean shopProtectionEnabled;
    private boolean quickShopHookEnabled;
    private boolean chestShopHookEnabled;
    private List<String> signShopHeaders;

    public PluginConfig(JavaPlugin plugin) {
        this.plugin = plugin;
        reload();
    }

    public void reload() {
        plugin.saveDefaultConfig();
        plugin.reloadConfig();
        FileConfiguration cfg = plugin.getConfig();

        this.language = sanitizeString(cfg.getString("language", "en_US"), "en_US");
        this.storageType = RuleStorageType.fromName(cfg.getString("storage.type", "SQLITE"));
        this.sqliteFile = sanitizeString(cfg.getString("storage.sqlite-file", "rules.db"), "rules.db");
        this.yamlFile = sanitizeString(cfg.getString("storage.yaml-file", "region-block-rules.yml"), "region-block-rules.yml");

        List<String> allowedWorlds = cfg.getStringList("worlds.allowed-worlds");
        List<String> blockedWorlds = cfg.getStringList("worlds.blocked-worlds");
        List<String> blockedRegions = cfg.getStringList("worlds.blocked-regions");
        List<String> blockedMaterials = cfg.getStringList("worlds.blocked-materials");
        boolean bedsNormalOnly = cfg.getBoolean("worlds.allow-beds-only-in-normal-world", true);
        this.worldRegionPolicy = new WorldRegionPolicy(
                allowedWorlds,
                blockedWorlds,
                blockedRegions,
                blockedMaterials,
                bedsNormalOnly
        );

        this.defaultLimit = Math.max(1, cfg.getInt("limits.default-limit", 25));
        this.unlimitedValue = Math.max(1000, cfg.getInt("limits.unlimited-value", 999_999));
        this.maxWhitelistPerBlock = Math.max(1, Math.min(280, cfg.getInt("limits.max-whitelist-per-block", 28)));

        this.editTimeoutSeconds = Math.max(15, cfg.getInt("behavior.edit-timeout-seconds", 300));
        this.highlightDurationSeconds = Math.max(3, cfg.getInt("behavior.highlight-duration-seconds", 15));
        this.clearConfirmSeconds = Math.max(2, cfg.getInt("behavior.clear-confirm-seconds", 5));
        this.chatInputTimeoutSeconds = Math.max(10, cfg.getInt("behavior.chat-input-timeout-seconds", 30));
        this.maxChatTextLength = Math.max(16, Math.min(256, cfg.getInt("behavior.max-chat-text-length", 120)));
        this.denyMessageCooldownMs = Math.max(0L, cfg.getLong("behavior.deny-message-cooldown-ms", 1500L));
        this.particleRadius = Math.max(4.0, cfg.getDouble("behavior.particle-radius", 32.0));
        this.focusedParticleRadius = Math.max(8.0, cfg.getDouble("behavior.focused-particle-radius", 48.0));
        this.protectLecternBooksFromGuests = cfg.getBoolean("behavior.protect-lectern-books-from-guests", true);

        this.blockGuiBackCommand = trimOrEmpty(cfg.getString("gui.block-back-command", ""));
        this.flagsGuiEnabled = cfg.getBoolean("gui.flags-enabled", true);
        this.flagsGuiBackCommand = trimOrEmpty(cfg.getString("gui.flags-back-command", ""));
        this.flagsGuiLockedClickCommand = trimOrEmpty(cfg.getString("gui.flags-locked-click-command", ""));

        this.vaultEnabled = cfg.getBoolean("integrations.vault-enabled", true);
        this.shopProtectionEnabled = cfg.getBoolean("integrations.shop-protection.enabled", true);
        this.quickShopHookEnabled = cfg.getBoolean("integrations.shop-protection.quickshop-hook", true);
        this.chestShopHookEnabled = cfg.getBoolean("integrations.shop-protection.chestshop-hook", true);

        List<String> rawHeaders = cfg.getStringList("integrations.shop-protection.sign-shop-headers");
        List<String> headers = new ArrayList<>();
        for (String h : rawHeaders) {
            if (h != null && !h.isBlank()) {
                headers.add(h.trim().toLowerCase(Locale.ROOT));
            }
        }
        this.signShopHeaders = Collections.unmodifiableList(headers);
    }

    public String getLanguage() {
        return language;
    }

    public WorldRegionPolicy getWorldRegionPolicy() {
        return worldRegionPolicy;
    }

    public boolean isWorldAllowed(String worldName) {
        return worldRegionPolicy.isWorldAllowed(worldName);
    }

    public boolean isRegionBlocked(String regionId) {
        return worldRegionPolicy.isRegionBlocked(regionId);
    }

    public Set<String> getAllowedWorlds() {
        return worldRegionPolicy.allowedWorlds();
    }

    public Set<String> getBlockedWorlds() {
        return worldRegionPolicy.blockedWorlds();
    }

    public Set<String> getBlockedRegions() {
        return worldRegionPolicy.blockedRegions();
    }

    public int getClearConfirmSeconds() {
        return clearConfirmSeconds;
    }

    public int getChatInputTimeoutSeconds() {
        return chatInputTimeoutSeconds;
    }

    public int getMaxChatTextLength() {
        return maxChatTextLength;
    }

    public boolean isVaultEnabled() {
        return vaultEnabled;
    }

    public boolean isFlagsGuiEnabled() {
        return flagsGuiEnabled;
    }

    public String getFlagsGuiBackCommand() {
        return flagsGuiBackCommand;
    }

    public String getFlagsGuiLockedClickCommand() {
        return flagsGuiLockedClickCommand;
    }

    public String getBlockGuiBackCommand() {
        return blockGuiBackCommand;
    }

    public int getDefaultLimit() {
        return defaultLimit;
    }

    public int getUnlimitedValue() {
        return unlimitedValue;
    }

    public RuleStorageType getStorageType() {
        return storageType;
    }

    public String getSqliteFile() {
        return sqliteFile;
    }

    public String getYamlFile() {
        return yamlFile;
    }

    public int getEditTimeoutSeconds() {
        return editTimeoutSeconds;
    }

    public int getHighlightDurationSeconds() {
        return highlightDurationSeconds;
    }

    public long getDenyMessageCooldownMs() {
        return denyMessageCooldownMs;
    }

    public double getParticleRadius() {
        return particleRadius;
    }

    public double getFocusedParticleRadius() {
        return focusedParticleRadius;
    }

    public int getMaxWhitelistPerBlock() {
        return maxWhitelistPerBlock;
    }

    public boolean isProtectLecternBooksFromGuests() {
        return protectLecternBooksFromGuests;
    }

    public boolean isShopProtectionEnabled() {
        return shopProtectionEnabled;
    }

    public boolean isQuickShopHookEnabled() {
        return quickShopHookEnabled;
    }

    public boolean isChestShopHookEnabled() {
        return chestShopHookEnabled;
    }

    public List<String> getSignShopHeaders() {
        return signShopHeaders;
    }

    private static String sanitizeString(String raw, String fallback) {
        return (raw == null || raw.isBlank()) ? fallback : raw.trim();
    }

    private static String trimOrEmpty(String raw) {
        return raw == null ? "" : raw.trim();
    }
}
