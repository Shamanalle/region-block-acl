package com.kasper.regionblockacl.common;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.kasper.regionblockacl.common.model.AccessMode;
import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;

@DisplayName("Brand-Leak, i18n Parity, Config/Metadata & CHANGELOG Compliance")
final class BrandLeakAndI18nTest {

    private static final Pattern PLACEHOLDER_PATTERN = Pattern.compile("\\{([a-zA-Z0-9_.-]+)\\}");
    private static final Pattern LITERAL_LANG_CALL = Pattern.compile("\\.(?:raw|rawList)\\s*\\(\\s*\"([a-zA-Z0-9_.-]+)\"\\s*[,)]");
    private static final Pattern TERNARY_LANG_CALL = Pattern.compile(
            "\\.(?:raw|rawList)\\s*\\([^?;]+\\?\\s*\"([a-zA-Z0-9_.-]+)\"\\s*:\\s*\"([a-zA-Z0-9_.-]+)\"\\s*[,)]");
    private static final Pattern README_IMAGE_REF = Pattern.compile("!\\[[^\\]]*\\]\\((docs/images/[^)]+\\.png)\\)");

    private static final List<String> FORBIDDEN_TOKENS = List.of(
            "ADRA" + "STEYA",
            "adre" + "steya",
            "Фра" + "ер",
            "Козыр" + "ной",
            "Пап" + "ик",
            "Бедо" + "лага",
            "Просто" + "филя",
            "space_" + "orbit",
            "spawn_" + "valley",
            "bw_" + "hub",
            "pvp_" + "safe",
            "ffa_" + "safe",
            "dm open " + "claims",
            "Pack" + "Visuals",
            "Contraband" + "Spec",
            "Co-" + "Authored-By",
            "Claude-" + "Session",
            "Generated " + "with"
    );

    private static final Set<String> IGNORED_DIR_NAMES = Set.of(
            ".git", ".gradle", "build", "reference"
    );

    private static final Set<String> IGNORED_ROOT_FILES = Set.of(
            "PROMPT.md", "AGENTS.md", "CLAUDE.md"
    );

    private static final Set<String> BINARY_EXTENSIONS = Set.of(
            ".png", ".jpg", ".jpeg", ".gif", ".ico", ".jar", ".class", ".zip", ".db", ".sqlite"
    );

    private static Path repoRoot;

    @BeforeAll
    static void locateRepoRoot() {
        Path cur = Path.of("").toAbsolutePath().normalize();
        while (cur != null) {
            if (Files.isRegularFile(cur.resolve("settings.gradle"))
                    && Files.isRegularFile(cur.resolve("bukkit/src/main/resources/plugin.yml"))) {
                repoRoot = cur;
                return;
            }
            cur = cur.getParent();
        }
        throw new IllegalStateException("Could not locate repository root from " + Path.of("").toAbsolutePath());
    }

    @Test
    void workspaceContainsZeroBrandServerOrAiTrailerLeaks() throws IOException {
        List<String> violations = new ArrayList<>();
        try (Stream<Path> walk = Files.walk(repoRoot)) {
            List<Path> files = walk
                    .filter(Files::isRegularFile)
                    .filter(BrandLeakAndI18nTest::shouldScanForLeaks)
                    .toList();

            assertFalse(files.isEmpty(), "Expected workspace text files to scan");

            for (Path file : files) {
                String content = Files.readString(file, StandardCharsets.UTF_8);
                String lower = content.toLowerCase(Locale.ROOT);
                for (String token : FORBIDDEN_TOKENS) {
                    if (lower.contains(token.toLowerCase(Locale.ROOT))) {
                        violations.add(repoRoot.relativize(file) + " matched forbidden token: " + token);
                    }
                }
            }
        }
        assertTrue(violations.isEmpty(), "Brand/server/AI leaks found:\n" + String.join("\n", violations));
    }

    @Test
    void enUsAndRuRuHaveExactLeafKeyTypeAndPlaceholderParity() throws IOException {
        Map<String, Object> enLeaves = flattenYaml(loadYamlMap(repoRoot.resolve("bukkit/src/main/resources/lang/en_US.yml")));
        Map<String, Object> ruLeaves = flattenYaml(loadYamlMap(repoRoot.resolve("bukkit/src/main/resources/lang/ru_RU.yml")));

        assertFalse(enLeaves.isEmpty(), "en_US.yml must not be empty");
        assertFalse(ruLeaves.isEmpty(), "ru_RU.yml must not be empty");

        Set<String> missingInRu = new TreeSet<>(enLeaves.keySet());
        missingInRu.removeAll(ruLeaves.keySet());
        assertTrue(missingInRu.isEmpty(), "Keys present in en_US.yml but missing in ru_RU.yml: " + missingInRu);

        Set<String> extraInRu = new TreeSet<>(ruLeaves.keySet());
        extraInRu.removeAll(enLeaves.keySet());
        assertTrue(extraInRu.isEmpty(), "Keys present in ru_RU.yml but missing in en_US.yml: " + extraInRu);

        List<String> parityErrors = new ArrayList<>();
        for (Map.Entry<String, Object> entry : enLeaves.entrySet()) {
            String key = entry.getKey();
            Object enVal = entry.getValue();
            Object ruVal = ruLeaves.get(key);

            boolean enIsList = enVal instanceof List<?>;
            boolean ruIsList = ruVal instanceof List<?>;
            if (enIsList != ruIsList) {
                parityErrors.add(key + ": value type mismatch (en list=" + enIsList + ", ru list=" + ruIsList + ")");
                continue;
            }

            if (enIsList) {
                List<?> enList = (List<?>) enVal;
                List<?> ruList = (List<?>) ruVal;
                if (enList.isEmpty() || ruList.isEmpty()) {
                    parityErrors.add(key + ": list must not be empty");
                }
            } else {
                String enStr = String.valueOf(enVal);
                String ruStr = String.valueOf(ruVal);
                if (enStr.isBlank() || ruStr.isBlank()) {
                    parityErrors.add(key + ": string value must not be blank");
                }
            }

            Set<String> enPlaceholders = extractPlaceholders(enVal);
            Set<String> ruPlaceholders = extractPlaceholders(ruVal);
            if (!enPlaceholders.equals(ruPlaceholders)) {
                parityErrors.add(key + ": placeholder mismatch en=" + enPlaceholders + " vs ru=" + ruPlaceholders);
            }
        }
        assertTrue(parityErrors.isEmpty(), "i18n parity mismatches:\n" + String.join("\n", parityErrors));
    }

    @Test
    void everyBukkitLangKeyCallAndDynamicFlagsKeyExistsInBothLocales() throws IOException {
        Map<String, Object> enLeaves = flattenYaml(loadYamlMap(repoRoot.resolve("bukkit/src/main/resources/lang/en_US.yml")));
        Map<String, Object> ruLeaves = flattenYaml(loadYamlMap(repoRoot.resolve("bukkit/src/main/resources/lang/ru_RU.yml")));

        Set<String> referencedKeys = new TreeSet<>();
        Path bukkitSrc = repoRoot.resolve("bukkit/src/main/java");
        try (Stream<Path> walk = Files.walk(bukkitSrc)) {
            List<Path> javaFiles = walk
                    .filter(Files::isRegularFile)
                    .filter(p -> p.getFileName().toString().endsWith(".java"))
                    .toList();
            assertFalse(javaFiles.isEmpty(), "Expected :bukkit Java files");

            for (Path javaFile : javaFiles) {
                String content = Files.readString(javaFile, StandardCharsets.UTF_8);

                Matcher literal = LITERAL_LANG_CALL.matcher(content);
                while (literal.find()) {
                    referencedKeys.add(literal.group(1));
                }

                Matcher ternary = TERNARY_LANG_CALL.matcher(content);
                while (ternary.find()) {
                    referencedKeys.add(ternary.group(1));
                    referencedKeys.add(ternary.group(2));
                }
            }
        }

        // Dynamic AccessMode keys used via "block.modes." + mode.langKey() + ".{title,hint,lore}"
        for (AccessMode mode : AccessMode.values()) {
            referencedKeys.add("block.modes." + mode.langKey() + ".title");
            referencedKeys.add("block.modes." + mode.langKey() + ".hint");
            referencedKeys.add("block.modes." + mode.langKey() + ".lore");
        }
        referencedKeys.add("block.deny-owner-only");
        referencedKeys.add("block.deny-guests");
        referencedKeys.add("block.deny-whitelist");
        referencedKeys.add("block.deny-lectern-steal");

        // Dynamic flags-gui.yml keys: flags.items.<flag>.{name,description} and time-presets[*].label-key
        Map<String, Object> flagsGui = loadYamlMap(repoRoot.resolve("bukkit/src/main/resources/flags-gui.yml"));
        Map<String, Object> flagsSection = asMap(flagsGui.get("flags"));
        assertNotNull(flagsSection, "flags-gui.yml must define 'flags'");
        assertFalse(flagsSection.isEmpty(), "flags-gui.yml must define at least one flag");
        for (String flagName : flagsSection.keySet()) {
            referencedKeys.add("flags.items." + flagName + ".name");
            referencedKeys.add("flags.items." + flagName + ".description");
        }

        List<?> presets = asList(flagsGui.get("time-presets"));
        assertNotNull(presets, "flags-gui.yml must define 'time-presets'");
        for (Object presetObj : presets) {
            Map<String, Object> preset = asMap(presetObj);
            if (preset != null && preset.get("label-key") instanceof String labelKey && !labelKey.isBlank()) {
                referencedKeys.add(labelKey);
            }
        }

        assertTrue(referencedKeys.size() >= 100, "Expected comprehensive lang key extraction, got " + referencedKeys.size());

        List<String> missing = new ArrayList<>();
        for (String key : referencedKeys) {
            if (!enLeaves.containsKey(key)) {
                missing.add("en_US.yml missing: " + key);
            }
            if (!ruLeaves.containsKey(key)) {
                missing.add("ru_RU.yml missing: " + key);
            }
        }
        assertTrue(missing.isEmpty(), "Missing localized keys:\n" + String.join("\n", missing));
    }

    @Test
    void pluginConfigFlagsGuiAndPublishJsonParseAndContainRequiredMetadata() throws IOException {
        // 1. plugin.yml
        Map<String, Object> pluginYml = loadYamlMap(repoRoot.resolve("bukkit/src/main/resources/plugin.yml"));
        assertEquals("RegionBlockACL", pluginYml.get("name"));
        assertEquals("${version}", pluginYml.get("version"));
        assertEquals("com.kasper.regionblockacl.RegionBlockAclPlugin", pluginYml.get("main"));
        assertEquals("1.20", String.valueOf(pluginYml.get("api-version")));
        assertEquals(Boolean.TRUE, pluginYml.get("folia-supported"));
        assertEquals("Shamanalle", pluginYml.get("author"));
        List<?> depend = asList(pluginYml.get("depend"));
        assertNotNull(depend);
        assertTrue(depend.contains("WorldGuard"));

        Map<String, Object> commands = asMap(pluginYml.get("commands"));
        assertNotNull(commands);
        assertTrue(commands.containsKey("rgblock"));
        assertTrue(commands.containsKey("rgflags"));
        assertTrue(commands.containsKey("regionblockacl"));

        // 2. config.yml
        Map<String, Object> configYml = loadYamlMap(repoRoot.resolve("bukkit/src/main/resources/config.yml"));
        assertEquals("en_US", configYml.get("language"));
        Map<String, Object> storage = asMap(configYml.get("storage"));
        assertNotNull(storage);
        assertEquals("SQLITE", storage.get("type"));
        Map<String, Object> worlds = asMap(configYml.get("worlds"));
        assertNotNull(worlds);
        assertTrue(worlds.containsKey("allowed-worlds"));
        assertTrue(worlds.containsKey("blocked-worlds"));
        assertTrue(worlds.containsKey("blocked-regions"));
        assertTrue(worlds.containsKey("blocked-materials"));
        Map<String, Object> limits = asMap(configYml.get("limits"));
        assertNotNull(limits);
        assertTrue(limits.containsKey("default-limit"));
        assertTrue(limits.containsKey("max-whitelist-per-block"));

        // 3. flags-gui.yml
        Map<String, Object> flagsGui = loadYamlMap(repoRoot.resolve("bukkit/src/main/resources/flags-gui.yml"));
        Map<String, Object> gui = asMap(flagsGui.get("gui"));
        assertNotNull(gui);
        assertEquals(54, ((Number) gui.get("size")).intValue());
        Map<String, Object> flags = asMap(flagsGui.get("flags"));
        assertNotNull(flags);
        assertTrue(flags.size() >= 20, "Expected rich default flags set in flags-gui.yml");
        Set<Integer> usedSlots = new LinkedHashSet<>();
        for (Map.Entry<String, Object> entry : flags.entrySet()) {
            Map<String, Object> flagCfg = asMap(entry.getValue());
            assertNotNull(flagCfg, "Flag config must be a map: " + entry.getKey());
            int slot = ((Number) flagCfg.get("slot")).intValue();
            assertTrue(slot >= 0 && slot < 54, "Slot out of bounds for " + entry.getKey());
            assertTrue(usedSlots.add(slot), "Duplicate slot " + slot + " in flags-gui.yml (" + entry.getKey() + ")");
        }

        // 4. .github/publish.json (JSON is valid YAML 1.2, parse cleanly via SnakeYAML)
        Map<String, Object> publishJson = loadYamlMap(repoRoot.resolve(".github/publish.json"));
        assertEquals("RegionBlockACL", publishJson.get("project"));
        assertEquals("Shamanalle", publishJson.get("author"));
        assertEquals("MIT", publishJson.get("license"));

        List<?> mcVersions = asList(publishJson.get("minecraft_versions"));
        assertNotNull(mcVersions);
        assertTrue(mcVersions.contains("1.20.4"), "publish.json must include 1.20.4");
        assertTrue(mcVersions.contains("26.3"), "publish.json must include 26.3");

        Map<String, Object> modrinth = asMap(publishJson.get("modrinth"));
        Map<String, Object> curseforge = asMap(publishJson.get("curseforge_plugin"));
        Map<String, Object> hangar = asMap(publishJson.get("hangar"));
        assertNotNull(modrinth, "publish.json must define modrinth");
        assertNotNull(curseforge, "publish.json must define curseforge_plugin");
        assertNotNull(hangar, "publish.json must define hangar");

        List<?> modrinthVersions = asList(modrinth.get("game_versions"));
        assertNotNull(modrinthVersions);
        assertTrue(modrinthVersions.contains("1.20.4") && modrinthVersions.contains("26.3"));
        List<?> cfVersions = asList(curseforge.get("game_versions"));
        assertNotNull(cfVersions);
        assertTrue(cfVersions.contains("1.20.4") && cfVersions.contains("26.3"));
        Map<String, Object> hangarPlatforms = asMap(hangar.get("platforms"));
        assertNotNull(hangarPlatforms);
        List<?> hangarPaper = asList(hangarPlatforms.get("PAPER"));
        assertNotNull(hangarPaper);
        assertTrue(hangarPaper.stream().anyMatch(v -> String.valueOf(v).contains("1.20.4") && String.valueOf(v).contains("26.3")));
    }

    @Test
    void allFiveReadmeImagesExistAndAreValidPngFiles() throws IOException {
        Set<String> expectedImages = Set.of(
                "docs/images/social-preview.png",
                "docs/images/block-acl-gui.png",
                "docs/images/whitelist-gui.png",
                "docs/images/particles-edit.png",
                "docs/images/flags-gui.png"
        );

        for (String readmeName : List.of("README.md", "README.ru.md")) {
            String content = Files.readString(repoRoot.resolve(readmeName), StandardCharsets.UTF_8);
            Set<String> foundRefs = new LinkedHashSet<>();
            Matcher m = README_IMAGE_REF.matcher(content);
            while (m.find()) {
                foundRefs.add(m.group(1));
            }
            assertEquals(expectedImages, foundRefs,
                    readmeName + " must reference all 5 expected PNG screenshots in docs/images/");
        }

        byte[] pngMagic = new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A};
        for (String relPath : expectedImages) {
            Path img = repoRoot.resolve(relPath);
            assertTrue(Files.isRegularFile(img), "Missing image: " + relPath);
            byte[] bytes = Files.readAllBytes(img);
            assertTrue(bytes.length > pngMagic.length, "Image too small: " + relPath);
            for (int i = 0; i < pngMagic.length; i++) {
                assertEquals(pngMagic[i], bytes[i], "Invalid PNG signature in " + relPath);
            }
        }
    }

    @Test
    void changelogAdheresStrictlyToPlayerFacingPolicy() throws IOException {
        String changelog = Files.readString(repoRoot.resolve("CHANGELOG.md"), StandardCharsets.UTF_8);
        assertTrue(changelog.contains("## [1.0.0]"), "CHANGELOG.md must contain a [1.0.0] release section");
        assertTrue(changelog.contains("/rgblock"), "CHANGELOG.md should mention /rgblock for players");
        assertTrue(changelog.contains("/rgflags"), "CHANGELOG.md should mention /rgflags for players");

        List<String> disallowedInternalTerms = List.of(
                // Class names
                "AclEvaluator", "BlockCanonicalizer", "BukkitBlockCanonicalizer", "PermissionLimitResolver",
                "SqliteRuleStorage", "YamlRuleStorage", "RegionBlockAccessManager", "RegionFlagsMenuManager",
                "WhitelistGuiManager", "VaultEconomyHook", "VersionCompat", "WorldGuardCompat",
                "FoliaScheduler", "PlatformUi", "PaperPlatformUi", "SpigotPlatformUi", "ChatInputService",
                // Test / CI / build internals
                "JUnit", "BlockCanonicalizerTest", "AclEvaluationMatrixTest", "RuleStorageTest",
                "gradlew", "shadowJar", "github/workflows", "compat-bukkit", "compat-26", "PRAGMA", "WAL",
                // Raw config keys
                "allow-beds-only-in-normal-world", "protect-lectern-books-from-guests",
                "deny-message-cooldown-ms", "check-worldguard-permissions",
                "charge-on-reset", "reset-all-slot", "sqlite-file", "yaml-file",
                "blocked-materials", "allowed-worlds", "blocked-worlds", "blocked-regions"
        );

        List<String> violations = new ArrayList<>();
        for (String forbidden : disallowedInternalTerms) {
            if (changelog.contains(forbidden)) {
                violations.add("CHANGELOG.md must not expose internal detail: " + forbidden);
            }
        }
        assertTrue(violations.isEmpty(), String.join("\n", violations));
    }

    private static boolean shouldScanForLeaks(Path file) {
        Path rel = repoRoot.relativize(file);
        if (rel.getNameCount() == 1 && IGNORED_ROOT_FILES.contains(rel.getFileName().toString())) {
            return false;
        }
        for (Path part : rel) {
            if (IGNORED_DIR_NAMES.contains(part.toString())) {
                return false;
            }
        }
        String name = rel.getFileName().toString().toLowerCase(Locale.ROOT);
        for (String ext : BINARY_EXTENSIONS) {
            if (name.endsWith(ext)) {
                return false;
            }
        }
        return true;
    }

    private static Map<String, Object> loadYamlMap(Path path) throws IOException {
        Yaml yaml = new Yaml(new SafeConstructor(new LoaderOptions()));
        try (Reader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
            Object parsed = yaml.load(reader);
            Map<String, Object> map = asMap(parsed);
            assertNotNull(map, "Expected YAML mapping at top level of " + path);
            return map;
        }
    }

    private static Map<String, Object> flattenYaml(Map<String, Object> root) {
        Map<String, Object> out = new LinkedHashMap<>();
        flattenInto("", root, out);
        return out;
    }

    private static void flattenInto(String prefix, Map<String, Object> map, Map<String, Object> out) {
        for (Map.Entry<String, Object> entry : map.entrySet()) {
            String key = prefix.isEmpty() ? entry.getKey() : prefix + "." + entry.getKey();
            Map<String, Object> child = asMap(entry.getValue());
            if (child != null) {
                flattenInto(key, child, out);
            } else {
                out.put(key, entry.getValue());
            }
        }
    }

    private static Set<String> extractPlaceholders(Object value) {
        Set<String> placeholders = new TreeSet<>();
        if (value instanceof List<?> list) {
            for (Object item : list) {
                collectPlaceholders(String.valueOf(item), placeholders);
            }
        } else if (value != null) {
            collectPlaceholders(String.valueOf(value), placeholders);
        }
        return placeholders;
    }

    private static void collectPlaceholders(String text, Set<String> target) {
        Matcher matcher = PLACEHOLDER_PATTERN.matcher(text);
        while (matcher.find()) {
            target.add(matcher.group(1));
        }
    }

    private static Map<String, Object> asMap(Object obj) {
        if (!(obj instanceof Map<?, ?> raw)) {
            return null;
        }
        Map<String, Object> out = new LinkedHashMap<>(raw.size());
        for (Map.Entry<?, ?> entry : raw.entrySet()) {
            out.put(String.valueOf(entry.getKey()), entry.getValue());
        }
        return out;
    }

    private static List<?> asList(Object obj) {
        return obj instanceof List<?> list ? list : null;
    }
}
