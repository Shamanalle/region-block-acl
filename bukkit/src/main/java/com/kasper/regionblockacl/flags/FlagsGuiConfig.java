package com.kasper.regionblockacl.flags;

import com.kasper.regionblockacl.RegionBlockAclPlugin;
import com.kasper.regionblockacl.platform.VersionCompat;
import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

/**
 * Loads and hot-reloads {@code flags-gui.yml}, defining the Visual WorldGuard Flags GUI layout,
 * flag entries, per-flag permissions, optional Vault costs, and time-lock presets.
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
            Map<Integer, FlagEntry> entriesBySlot
    ) {
    }

    private FlagsGuiConfig(RegionBlockAclPlugin plugin) {
        this.plugin = plugin;
        this.snapshot = new Snapshot(
                FIXED_GUI_SIZE,
                Material.ORANGE_STAINED_GLASS_PANE,
                Material.GRAY_STAINED_GLASS_PANE,
                43,
                true,
                false,
                DEFAULT_TIME_PRESETS,
                List.of(),
                Map.of()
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
        int resetAllSlot = yaml.getInt("gui.reset-all-slot", 43);
        if (resetAllSlot >= FIXED_GUI_SIZE || resetAllSlot == 4 || resetAllSlot == 45 || resetAllSlot == 49) {
            plugin.getLogger().warning("[FlagsGUI] Invalid gui.reset-all-slot=" + resetAllSlot + "; defaulting to 43.");
            resetAllSlot = 43;
        }
        boolean checkWgPerms = yaml.getBoolean("gui.check-worldguard-permissions", true);
        boolean chargeOnReset = yaml.getBoolean("gui.charge-on-reset", false);

        List<TimePreset> presets = parseTimePresets(yaml);
        List<FlagEntry> parsedEntries = parseFlagEntries(yaml, resetAllSlot);
        Map<Integer, FlagEntry> bySlot = new LinkedHashMap<>();
        for (FlagEntry entry : parsedEntries) {
            bySlot.put(entry.slot(), entry);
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
                Collections.unmodifiableMap(bySlot)
        );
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
        Map<Integer, String> claimedSlots = new LinkedHashMap<>();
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

            int slot = entrySec.getInt("slot", -1);
            if (slot < 0 || slot >= FIXED_GUI_SIZE) {
                plugin.getLogger().warning("[FlagsGUI] Skipping flag '" + flagName + "': slot " + slot + " is out of range (0..53).");
                continue;
            }
            if (slot == 4 || slot == 45 || slot == 49 || slot == resetAllSlot) {
                plugin.getLogger().warning("[FlagsGUI] Skipping flag '" + flagName + "': slot " + slot + " is reserved for GUI navigation.");
                continue;
            }
            if (claimedSlots.containsKey(slot)) {
                plugin.getLogger().warning("[FlagsGUI] Skipping flag '" + flagName + "': slot " + slot
                        + " is already used by '" + claimedSlots.get(slot) + "'.");
                continue;
            }

            String kindRaw = entrySec.getString("kind", "STATE");
            FlagKind kind = FlagKind.parse(kindRaw);
            if (kind == null) {
                plugin.getLogger().warning("[FlagsGUI] Unknown kind '" + kindRaw + "' for flag '" + flagName + "'; defaulting to STATE.");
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

            claimedSlots.put(slot, flagName);
            list.add(new FlagEntry(
                    flagName,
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

    public Map<Integer, FlagEntry> getEntriesBySlot() {
        return snapshot.entriesBySlot();
    }

    public FlagEntry getEntryAtSlot(int slot) {
        return snapshot.entriesBySlot().get(slot);
    }
}
