package com.kasper.regionblockacl.config;

import java.io.File;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Loads localized message bundles from {@code plugins/RegionBlockACL/lang/<locale>.yml}
 * with automatic fallback to bundled defaults and {@code en_US}.
 */
public final class LangManager {

    private static final String DEFAULT_LOCALE = "en_US";
    private static final List<String> BUNDLED_LOCALES = List.of("en_US", "ru_RU");

    private final JavaPlugin plugin;
    private String localeCode = DEFAULT_LOCALE;
    private YamlConfiguration primary = new YamlConfiguration();
    private YamlConfiguration fallback = new YamlConfiguration();

    public LangManager(JavaPlugin plugin) {
        this.plugin = plugin;
    }

    public void reload(String requestedLocale) {
        ensureBundledFiles();
        this.localeCode = (requestedLocale == null || requestedLocale.isBlank())
                ? DEFAULT_LOCALE
                : requestedLocale.trim();

        this.fallback = loadEmbedded(DEFAULT_LOCALE);
        YamlConfiguration embeddedSelected = loadEmbedded(localeCode);
        File externalFile = new File(new File(plugin.getDataFolder(), "lang"), localeCode + ".yml");
        if (externalFile.isFile()) {
            YamlConfiguration disk = YamlConfiguration.loadConfiguration(externalFile);
            if (!embeddedSelected.getKeys(true).isEmpty()) {
                disk.setDefaults(embeddedSelected);
            } else {
                disk.setDefaults(fallback);
            }
            this.primary = disk;
        } else if (!embeddedSelected.getKeys(true).isEmpty()) {
            this.primary = embeddedSelected;
        } else {
            plugin.getLogger().warning("Locale file lang/" + localeCode + ".yml not found; falling back to " + DEFAULT_LOCALE);
            this.localeCode = DEFAULT_LOCALE;
            this.primary = fallback;
        }
    }

    public String getLocaleCode() {
        return localeCode;
    }

    public String raw(String key) {
        if (key == null || key.isEmpty()) {
            return "";
        }
        String value = primary.getString(key);
        if (value == null) {
            value = fallback.getString(key);
        }
        return value != null ? value : key;
    }

    public String raw(String key, Map<String, String> placeholders) {
        String template = raw(key);
        if (placeholders == null || placeholders.isEmpty()) {
            return template;
        }
        String result = template;
        for (Map.Entry<String, String> entry : placeholders.entrySet()) {
            if (entry.getKey() == null) {
                continue;
            }
            String replacement = entry.getValue() == null ? "" : entry.getValue();
            result = result.replace("{" + entry.getKey() + "}", replacement);
        }
        return result;
    }

    public String raw(String key, String... kvPairs) {
        String result = raw(key);
        if (kvPairs == null || kvPairs.length < 2) {
            return result;
        }
        for (int i = 0; i + 1 < kvPairs.length; i += 2) {
            String placeholder = kvPairs[i];
            String replacement = kvPairs[i + 1] == null ? "" : kvPairs[i + 1];
            if (placeholder != null) {
                result = result.replace("{" + placeholder + "}", replacement);
            }
        }
        return result;
    }

    public List<String> rawList(String key) {
        if (key == null || key.isEmpty()) {
            return List.of();
        }
        List<String> lines = primary.contains(key, true) ? primary.getStringList(key) : null;
        if (lines == null || lines.isEmpty()) {
            lines = fallback.getStringList(key);
        }
        if (lines == null || lines.isEmpty()) {
            String single = raw(key);
            return single.equals(key) ? List.of() : List.of(single);
        }
        return Collections.unmodifiableList(new ArrayList<>(lines));
    }

    public List<String> rawList(String key, String... kvPairs) {
        List<String> base = rawList(key);
        if (base.isEmpty() || kvPairs == null || kvPairs.length < 2) {
            return base;
        }
        List<String> out = new ArrayList<>(base.size());
        for (String line : base) {
            String replaced = line;
            for (int i = 0; i + 1 < kvPairs.length; i += 2) {
                String placeholder = kvPairs[i];
                String replacement = kvPairs[i + 1] == null ? "" : kvPairs[i + 1];
                if (placeholder != null) {
                    replaced = replaced.replace("{" + placeholder + "}", replacement);
                }
            }
            out.add(replaced);
        }
        return Collections.unmodifiableList(out);
    }

    private void ensureBundledFiles() {
        File langDir = new File(plugin.getDataFolder(), "lang");
        if (!langDir.exists()) {
            langDir.mkdirs();
        }
        for (String code : BUNDLED_LOCALES) {
            String resourcePath = "lang/" + code + ".yml";
            File target = new File(plugin.getDataFolder(), resourcePath);
            if (!target.isFile() && plugin.getResource(resourcePath) != null) {
                plugin.saveResource(resourcePath, false);
            }
        }
    }

    private YamlConfiguration loadEmbedded(String code) {
        String resourcePath = "lang/" + code + ".yml";
        try (InputStream stream = plugin.getResource(resourcePath)) {
            if (stream == null) {
                return new YamlConfiguration();
            }
            try (InputStreamReader reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
                return YamlConfiguration.loadConfiguration(reader);
            }
        } catch (Throwable ex) {
            plugin.getLogger().warning("Failed to read bundled " + resourcePath + ": " + ex.getMessage());
            return new YamlConfiguration();
        }
    }
}
