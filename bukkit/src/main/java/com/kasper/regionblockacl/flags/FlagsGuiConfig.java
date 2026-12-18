package com.kasper.regionblockacl.flags;

import com.kasper.regionblockacl.RegionBlockAclPlugin;
import com.kasper.regionblockacl.platform.VersionCompat;
import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

/**
 * Loads and hot-reloads {@code flags-gui.yml}, defining the multi-page Visual WorldGuard Flags GUI
 * layout, flag entries, per-flag permissions, optional Vault costs, and time-lock presets.
 */
public final class FlagsGuiConfig {

    public enum FlagKind {
        STATE,
        WEATHER,
        TIME,
        TEXT,
        TITLE;

        public static FlagKind parse(String raw) {
            if (raw == null || raw.isBlank()) {
                return null;
            }
            try {
                return FlagKind.valueOf(raw.trim().toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException ignored) {
                return null;
            }
        }
    }

    public record TimePreset(String tickValue, String labelKey, String labelOverride) {
    }

    public record FlagEntry(
            String flagName,
            int page,
            int slot,
            FlagKind kind,
            Material icon,
            String permission,
            double cost,
            String displayNameOverride,
            String descriptionOverride
    ) {
        public String normalizedFlagName() {
            return flagName.toLowerCase(Locale.ROOT);
        }
    }

    private static final int FIXED_GUI_SIZE = 54;
    private static final int DEFAULT_RESET_ALL_SLOT = 53;
    private static final int[] AUTO_INNER_SLOTS = {
            10, 11, 12, 13, 14, 15, 16,
            19, 20, 21, 22, 23, 24, 25,
            28, 29, 30, 31, 32, 33, 34,
            37, 38, 39, 40, 41, 42, 43
    };
    private static final List<TimePreset> DEFAULT_TIME_PRESETS = List.of(
            new TimePreset("1000", "flags.time.morning", null),
            new TimePreset("6000", "flags.time.noon", null),
            new TimePreset("12500", "flags.time.sunset", null),
            new TimePreset("18000", "flags.time.midnight", null)
    );

    private final RegionBlockAclPlugin plugin;
    private volatile Snapshot snapshot;

    private record Snapshot(
            int size,
            Material borderMaterial,
            Material innerMaterial,
            int resetAllSlot,
            boolean checkWorldGuardPermissions,
            boolean chargeOnReset,
            List<TimePreset> timePresets,
            List<FlagEntry> entries,
            Map<Integer, Map<Integer, FlagEntry>> entriesByPageAndSlot,
            int pageCount
    ) {
    }

    private FlagsGuiConfig(RegionBlockAclPlugin plugin) {
        this.plugin = plugin;
        this.snapshot = new Snapshot(
                FIXED_GUI_SIZE,
                Material.ORANGE_STAINED_GLASS_PANE,
                Material.GRAY_STAINED_GLASS_PANE,
                DEFAULT_RESET_ALL_SLOT,
                true,
                false,
                DEFAULT_TIME_PRESETS,
                List.of(),
                Map.of(),
                1
        );
    }

    public static FlagsGuiConfig load(RegionBlockAclPlugin plugin) {
        FlagsGuiConfig config = new FlagsGuiConfig(plugin);
        config.reload();
        return config;
    }

    public void reload() {
        File dataFolder = plugin.getDataFolder();
        if (!dataFolder.exists()) {
            //noinspection ResultOfMethodCallIgnored
            dataFolder.mkdirs();
        }
        File file = new File(dataFolder, "flags-gui.yml");
        if (!file.exists()) {
            try {
                plugin.saveResource("flags-gui.yml", false);
            } catch (IllegalArgumentException ex) {
                plugin.getLogger().warning("[FlagsGUI] Default flags-gui.yml resource not found: " + ex.getMessage());
            }
        }

        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
        int configuredSize = yaml.getInt("gui.size", FIXED_GUI_SIZE);
        if (configuredSize != FIXED_GUI_SIZE) {
            plugin.getLogger().warning("[FlagsGUI] gui.size must be 54; using 54 instead of " + configuredSize + ".");
        }

        Material borderMat = VersionCompat.matchMaterialSafe(
                yaml.getString("gui.border-material", "ORANGE_STAINED_GLASS_PANE"),
                Material.ORANGE_STAINED_GLASS_PANE
        );
        Material innerMat = VersionCompat.matchMaterialSafe(
                yaml.getString("gui.inner-material", "GRAY_STAINED_GLASS_PANE"),
                Material.GRAY_STAINED_GLASS_PANE
        );
        int resetAllSlot = yaml.getInt("gui.reset-all-slot", DEFAULT_RESET_ALL_SLOT);
        if (resetAllSlot >= FIXED_GUI_SIZE || isReservedNavSlot(resetAllSlot)) {
            plugin.getLogger().warning("[FlagsGUI] Invalid gui.reset-all-slot=" + resetAllSlot
                    + "; defaulting to " + DEFAULT_RESET_ALL_SLOT + ".");
            resetAllSlot = DEFAULT_RESET_ALL_SLOT;
        }
        boolean checkWgPerms = yaml.getBoolean("gui.check-worldguard-permissions", true);
        boolean chargeOnReset = yaml.getBoolean("gui.charge-on-reset", false);

        List<TimePreset> presets = parseTimePresets(yaml);
        List<FlagEntry> parsedEntries = parseFlagEntries(yaml, resetAllSlot);

        Map<Integer, Map<Integer, FlagEntry>> byPage = new LinkedHashMap<>();
        int maxPage = 0;
        for (FlagEntry entry : parsedEntries) {
            if (entry.page() > maxPage) {
                maxPage = entry.page();
            }
            byPage.computeIfAbsent(entry.page(), k -> new LinkedHashMap<>()).put(entry.slot(), entry);
        }
        Map<Integer, Map<Integer, FlagEntry>> immutableByPage = new LinkedHashMap<>();
        for (Map.Entry<Integer, Map<Integer, FlagEntry>> e : byPage.entrySet()) {
            immutableByPage.put(e.getKey(), Collections.unmodifiableMap(e.getValue()));
        }

        this.snapshot = new Snapshot(
                FIXED_GUI_SIZE,
                borderMat,
                innerMat,
                resetAllSlot,
                checkWgPerms,
                chargeOnReset,
                Collections.unmodifiableList(presets),
                Collections.unmodifiableList(parsedEntries),
                Collections.unmodifiableMap(immutableByPage),
                Math.max(1, maxPage + 1)
        );
    }

    private static boolean isReservedNavSlot(int slot) {
        return slot == 4 || slot == 45 || slot == 47 || slot == 49 || slot == 51;
    }

    private List<TimePreset> parseTimePresets(YamlConfiguration yaml) {
        List<Map<?, ?>> rawList = yaml.getMapList("time-presets");
        if (rawList.isEmpty()) {
            return DEFAULT_TIME_PRESETS;
        }
        List<TimePreset> out = new ArrayList<>(rawList.size());
        for (Map<?, ?> item : rawList) {
            Object rawTicks = item.get("ticks");
            if (rawTicks == null) {
                rawTicks = item.get("value");
            }
            if (rawTicks == null) {
                continue;
            }
            String ticks = String.valueOf(rawTicks).trim();
            if (ticks.isEmpty()) {
                continue;
            }
            String labelKey = stringOrNull(item.get("label-key"));
            String labelOverride = stringOrNull(item.get("label"));
            out.add(new TimePreset(ticks, labelKey, labelOverride));
        }
        return out.isEmpty() ? DEFAULT_TIME_PRESETS : out;
    }

    private List<FlagEntry> parseFlagEntries(YamlConfiguration yaml, int resetAllSlot) {
        ConfigurationSection section = yaml.getConfigurationSection("flags");
        if (section == null) {
            return List.of();
        }
        List<FlagEntry> list = new ArrayList<>();
        Map<Integer, Map<Integer, String>> claimedByPage = new HashMap<>();

        for (String key : section.getKeys(false)) {
            ConfigurationSection entrySec = section.getConfigurationSection(key);
            if (entrySec == null) {
                continue;
            }
            if (!entrySec.getBoolean("enabled", true)) {
                continue;
            }
            String flagName = entrySec.getString("flag", key);
            if (flagName == null || flagName.isBlank()) {
                continue;
            }
            flagName = flagName.trim().toLowerCase(Locale.ROOT);

            int pageIdx = Math.max(0, entrySec.getInt("page", 1) - 1);
            int slot;
            if (entrySec.contains("slot")) {
                slot = entrySec.getInt("slot", -1);
                if (slot < 0 || slot >= FIXED_GUI_SIZE) {
                    plugin.getLogger().warning("[FlagsGUI] Skipping flag '" + flagName
                            + "': slot " + slot + " is out of range (0..53).");
                    continue;
                }
                if (isReservedNavSlot(slot) || slot == resetAllSlot) {
                    plugin.getLogger().warning("[FlagsGUI] Skipping flag '" + flagName
                            + "': slot " + slot + " is reserved for GUI navigation.");
                    continue;
                }
                Map<Integer, String> pageClaims = claimedByPage.computeIfAbsent(pageIdx, k -> new HashMap<>());
                if (pageClaims.containsKey(slot)) {
                    plugin.getLogger().warning("[FlagsGUI] Skipping flag '" + flagName
                            + "': page " + (pageIdx + 1) + " slot " + slot
                            + " is already used by '" + pageClaims.get(slot) + "'.");
                    continue;
                }
                pageClaims.put(slot, flagName);
            } else {
                int[] assigned = findNextFreeInnerSlot(claimedByPage, pageIdx, resetAllSlot);
                pageIdx = assigned[0];
                slot = assigned[1];
                claimedByPage.computeIfAbsent(pageIdx, k -> new HashMap<>()).put(slot, flagName);
            }

            String kindRaw = entrySec.getString("kind", "STATE");
            FlagKind kind = FlagKind.parse(kindRaw);
            if (kind == null) {
                plugin.getLogger().warning("[FlagsGUI] Unknown kind '" + kindRaw
                        + "' for flag '" + flagName + "'; defaulting to STATE.");
                kind = FlagKind.STATE;
            }

            String iconName = entrySec.getString("icon", "PAPER");
            Material icon = VersionCompat.matchMaterialSafe(iconName, Material.PAPER);

            String defaultPerm = "regionblockacl.flag." + flagName;
            String permission = entrySec.getString("permission", defaultPerm);
            if (permission == null || permission.isBlank()) {
                permission = defaultPerm;
            } else {
                permission = permission.trim();
            }

            double cost = Math.max(0.0, entrySec.getDouble("cost", 0.0));
            String displayNameOverride = trimToNull(entrySec.getString("display-name"));
            String descriptionOverride = trimToNull(entrySec.getString("description"));

            list.add(new FlagEntry(
                    flagName,
                    pageIdx,
                    slot,
                    kind,
                    icon,
                    permission,
                    cost,
                    displayNameOverride,
                    descriptionOverride
            ));
        }
        return list;
    }

    private static int[] findNextFreeInnerSlot(
            Map<Integer, Map<Integer, String>> claimedByPage,
            int startPage,
            int resetAllSlot
    ) {
        int page = Math.max(0, startPage);
        while (true) {
            Map<Integer, String> claims = claimedByPage.getOrDefault(page, Map.of());
            for (int candidate : AUTO_INNER_SLOTS) {
                if (candidate == resetAllSlot || isReservedNavSlot(candidate)) {
                    continue;
                }
                if (!claims.containsKey(candidate)) {
                    return new int[] {page, candidate};
                }
            }
            page++;
        }
    }

    private static String stringOrNull(Object obj) {
        if (obj == null) {
            return null;
        }
        return trimToNull(String.valueOf(obj));
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    public int getSize() {
        return snapshot.size();
    }

    public Material getBorderMaterial() {
        return snapshot.borderMaterial();
    }

    public Material getInnerMaterial() {
        return snapshot.innerMaterial();
    }

    public int getResetAllSlot() {
        return snapshot.resetAllSlot();
    }

    public boolean isCheckWorldGuardPermissions() {
        return snapshot.checkWorldGuardPermissions();
    }

    public boolean isChargeOnReset() {
        return snapshot.chargeOnReset();
    }

    public List<TimePreset> getTimePresets() {
        return snapshot.timePresets();
    }

    public List<FlagEntry> getEntries() {
        return snapshot.entries();
    }

    public int getPageCount() {
        return snapshot.pageCount();
    }

    public Map<Integer, FlagEntry> getEntriesBySlot() {
        return snapshot.entriesByPageAndSlot().getOrDefault(0, Map.of());
    }

    public FlagEntry getEntryAtSlot(int slot) {
        return getEntryAt(0, slot);
    }

    public FlagEntry getEntryAt(int page, int slot) {
        Map<Integer, FlagEntry> pageMap = snapshot.entriesByPageAndSlot().get(page);
        return pageMap != null ? pageMap.get(slot) : null;
    }
}
