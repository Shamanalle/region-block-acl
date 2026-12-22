package com.kasper.regionblockacl.common;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.kasper.regionblockacl.common.model.AccessMode;
import java.io.IOException;
import java.io.Reader;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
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

@DisplayName("Brand-Leak, i18n Parity, Release Metadata, Store Pages & CHANGELOG Compliance")
final class BrandLeakAndI18nTest {

    private static final int ONE_MIB = 1_048_576;
    private static final byte[] PNG_SIGNATURE = new byte[]{
            (byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A
    };

    private static final Pattern PLACEHOLDER_PATTERN = Pattern.compile("\\{([a-zA-Z0-9_.-]+)\\}");
    private static final Pattern LITERAL_LANG_CALL = Pattern.compile("\\.(?:raw|rawList)\\s*\\(\\s*\"([a-zA-Z0-9_.-]+)\"\\s*[,)]");
    private static final Pattern TERNARY_LANG_CALL = Pattern.compile(
            "\\.(?:raw|rawList)\\s*\\([^?;]+\\?\\s*\"([a-zA-Z0-9_.-]+)\"\\s*:\\s*\"([a-zA-Z0-9_.-]+)\"\\s*[,)]");
    private static final Pattern README_IMAGE_REF = Pattern.compile("!\\[[^\\]]*\\]\\((docs/images/[^)]+\\.png)\\)");
    private static final Pattern TOPIC_PATTERN = Pattern.compile("^[a-z0-9][a-z0-9-]{0,49}$");
    private static final Pattern STORE_NAME_LINE = Pattern.compile("(?m)^\\*\\*Name:\\*\\*\\s*(.+)$");
    private static final Pattern STORE_SUMMARY_LINE = Pattern.compile("(?m)^\\*\\*Summary:\\*\\*\\s*(.+)$");
    private static final Pattern DOC_IMAGE_PATH = Pattern.compile("docs/images/[a-zA-Z0-9_./-]+\\.png");
    private static final Pattern HTML_IMG_WIDTH = Pattern.compile("<img\\b[^>]*\\bwidth\\s*=\\s*\"(\\d+)\"[^>]*>");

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
            "chat-" + "items",
            "mob-" + "senses",
            "voice-" + "physics",
            "Aegis" + "2FA",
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
            ".png", ".jpg", ".jpeg", ".gif", ".ico", ".jar", ".class", ".zip", ".db", ".sqlite", ".woff2"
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

        // 3. flags-gui.yml (33 survival flags across 2 clean pages)
        Map<String, Object> flagsGui = loadYamlMap(repoRoot.resolve("bukkit/src/main/resources/flags-gui.yml"));
        Map<String, Object> gui = asMap(flagsGui.get("gui"));
        assertNotNull(gui);
        assertEquals(54, ((Number) gui.get("size")).intValue());
        int resetAllSlot = ((Number) gui.get("reset-all-slot")).intValue();
        assertEquals(53, resetAllSlot, "Expected default reset-all-slot to be 53 for full 28-slot page 1 grid");
        Map<String, Object> flags = asMap(flagsGui.get("flags"));
        assertNotNull(flags);
        assertEquals(33, flags.size(), "Expected 33 default survival flags in flags-gui.yml");
        Set<Integer> reservedSlots = Set.of(4, 45, 47, 49, 51, resetAllSlot);
        Set<String> usedPageSlots = new LinkedHashSet<>();
        for (Map.Entry<String, Object> entry : flags.entrySet()) {
            Map<String, Object> flagCfg = asMap(entry.getValue());
            assertNotNull(flagCfg, "Flag config must be a map: " + entry.getKey());
            int page = flagCfg.containsKey("page") ? ((Number) flagCfg.get("page")).intValue() : 1;
            assertTrue(page >= 1, "Page must be >= 1 for " + entry.getKey());
            int slot = ((Number) flagCfg.get("slot")).intValue();
            assertTrue(slot >= 0 && slot < 54, "Slot out of bounds for " + entry.getKey());
            assertFalse(reservedSlots.contains(slot),
                    "Flag " + entry.getKey() + " uses reserved navigation slot " + slot);
            assertTrue(usedPageSlots.add(page + ":" + slot),
                    "Duplicate page/slot (" + page + ":" + slot + ") in flags-gui.yml (" + entry.getKey() + ")");
        }

        // 4. Flat .github/publish.json (Shamanalle standard)
        Map<String, Object> publishJson = loadYamlMap(repoRoot.resolve(".github/publish.json"));
        assertEquals(Set.of("modrinth", "curseforge_plugin", "hangar", "channel"), publishJson.keySet(),
                ".github/publish.json must use the flat Shamanalle schema");
        for (String key : List.of("modrinth", "curseforge_plugin", "hangar", "channel")) {
            assertTrue(publishJson.get(key) instanceof String,
                    ".github/publish.json key '" + key + "' must be a string");
        }
        String channel = String.valueOf(publishJson.get("channel"));
        assertTrue(Set.of("release", "beta", "alpha").contains(channel),
                ".github/publish.json channel must be release, beta, or alpha; got: " + channel);
    }

    @Test
    void githubAboutJsonTemplatesAndGitattributesMatchStandard() throws IOException {
        // 1. .github/about.json
        Path aboutPath = repoRoot.resolve(".github/about.json");
        assertTrue(Files.isRegularFile(aboutPath), "Missing .github/about.json");
        assertLfOnly(aboutPath);
        Map<String, Object> aboutJson = loadYamlMap(aboutPath);
        Object descObj = aboutJson.get("description");
        assertTrue(descObj instanceof String, ".github/about.json description must be a string");
        String description = (String) descObj;
        assertFalse(description.isBlank(), ".github/about.json description must not be blank");
        assertTrue(description.length() <= 350,
                ".github/about.json description exceeds 350 chars: " + description.length());

        List<?> topics = asList(aboutJson.get("topics"));
        assertNotNull(topics, ".github/about.json must define 'topics'");
        assertTrue(!topics.isEmpty() && topics.size() <= 20,
                ".github/about.json topics count must be 1..20, got: " + topics.size());
        Set<String> seenTopics = new LinkedHashSet<>();
        for (Object topicObj : topics) {
            assertTrue(topicObj instanceof String, "Topic must be a string: " + topicObj);
            String topic = (String) topicObj;
            assertTrue(TOPIC_PATTERN.matcher(topic).matches(), "Invalid GitHub topic: " + topic);
            assertTrue(seenTopics.add(topic), "Duplicate topic in .github/about.json: " + topic);
        }

        // 2. .gitattributes
        Path gitattributes = repoRoot.resolve(".gitattributes");
        assertTrue(Files.isRegularFile(gitattributes), "Missing .gitattributes");
        assertLfOnly(gitattributes);
        String gitattrContent = Files.readString(gitattributes, StandardCharsets.UTF_8);
        assertTrue(gitattrContent.contains("eol=lf"), ".gitattributes must default to LF line endings");
        assertTrue(gitattrContent.contains("*.png binary"), ".gitattributes must mark *.png as binary");
        assertTrue(gitattrContent.contains("*.jar binary"), ".gitattributes must mark *.jar as binary");

        // 3. Pull request & issue templates
        Path prTemplate = repoRoot.resolve(".github/pull_request_template.md");
        assertTrue(Files.isRegularFile(prTemplate), "Missing .github/pull_request_template.md");
        assertLfOnly(prTemplate);
        assertFalse(Files.readString(prTemplate, StandardCharsets.UTF_8).isBlank(),
                ".github/pull_request_template.md must not be blank");

        for (String name : List.of("config.yml", "bug_report.yml", "feature_request.yml")) {
            Path templatePath = repoRoot.resolve(".github/ISSUE_TEMPLATE/" + name);
            assertTrue(Files.isRegularFile(templatePath), "Missing .github/ISSUE_TEMPLATE/" + name);
            assertLfOnly(templatePath);
            Map<String, Object> parsed = loadYamlMap(templatePath);
            assertFalse(parsed.isEmpty(), "Issue template YAML must not be empty: " + name);
        }
    }

    @Test
    void iconsGalleryJsonAndStorePagesMatchStandard() throws IOException {
        // 1. icon.png and docs/images/icon.png (valid 512x512 PNGs, identical bytes)
        Path rootIconPath = repoRoot.resolve("icon.png");
        Path docsIconPath = repoRoot.resolve("docs/images/icon.png");
        byte[] rootIconBytes = assertValidPng(rootIconPath, 512, 512, ONE_MIB);
        byte[] docsIconBytes = assertValidPng(docsIconPath, 512, 512, ONE_MIB);
        assertTrue(Arrays.equals(rootIconBytes, docsIconBytes),
                "icon.png and docs/images/icon.png must stay byte-identical");

        // 2. docs/gallery.json
        Path galleryPath = repoRoot.resolve("docs/gallery.json");
        assertTrue(Files.isRegularFile(galleryPath), "Missing docs/gallery.json");
        assertLfOnly(galleryPath);
        List<?> entries = loadYamlList(galleryPath);
        assertFalse(entries.isEmpty(), "docs/gallery.json must contain at least one entry");

        Set<String> seenTitles = new LinkedHashSet<>();
        for (Object item : entries) {
            Map<String, Object> entry = asMap(item);
            assertNotNull(entry, "Each docs/gallery.json entry must be a JSON object");

            Object fileObj = entry.get("file");
            assertTrue(fileObj instanceof String && !((String) fileObj).isBlank(),
                    "Gallery entry must define non-blank 'file'");
            String relFile = (String) fileObj;
            assertTrue(relFile.endsWith(".png"), "Gallery image must be a PNG: " + relFile);
            assertValidPng(repoRoot.resolve(relFile), -1, -1, ONE_MIB);

            Object titleObj = entry.get("title");
            assertTrue(titleObj instanceof String, "Gallery entry must define string 'title'");
            String title = ((String) titleObj).trim();
            assertFalse(title.isEmpty(), "Gallery title must not be empty for " + relFile);
            assertTrue(title.length() <= 100, "Gallery title exceeds 100 chars: " + title);
            assertTrue(seenTitles.add(title), "Duplicate gallery title: " + title);

            Object descObj = entry.get("description");
            assertTrue(descObj instanceof String && !((String) descObj).isBlank(),
                    "Gallery entry must define non-blank 'description' for " + relFile);
            assertTrue(entry.get("featured") instanceof Boolean,
                    "Gallery entry must define boolean 'featured' for " + relFile);
        }

        // 3. docs/store-description.md
        Path storeDescPath = repoRoot.resolve("docs/store-description.md");
        assertTrue(Files.isRegularFile(storeDescPath), "Missing docs/store-description.md");
        assertLfOnly(storeDescPath);
        String storeDesc = Files.readString(storeDescPath, StandardCharsets.UTF_8);
        Matcher nameMatcher = STORE_NAME_LINE.matcher(storeDesc);
        assertTrue(nameMatcher.find() && !nameMatcher.group(1).isBlank(),
                "docs/store-description.md must contain a non-blank **Name:** line");
        Matcher summaryMatcher = STORE_SUMMARY_LINE.matcher(storeDesc);
        assertTrue(summaryMatcher.find(), "docs/store-description.md must contain a **Summary:** line");
        String summary = summaryMatcher.group(1).trim();
        assertTrue(summary.length() >= 3 && summary.length() <= 250,
                "docs/store-description.md **Summary:** must be 3..250 chars (CurseForge & Modrinth), got "
                        + summary.length());
        assertTrue(storeDesc.contains("## English") && storeDesc.contains("## Русский"),
                "docs/store-description.md must include English and Russian sections");

        // 4. docs/modrinth.md, docs/curseforge-plugin.html, docs/hangar.md
        for (String docName : List.of("docs/modrinth.md", "docs/curseforge-plugin.html", "docs/hangar.md")) {
            Path docPath = repoRoot.resolve(docName);
            assertTrue(Files.isRegularFile(docPath), "Missing store page: " + docName);
            assertLfOnly(docPath);
            String content = Files.readString(docPath, StandardCharsets.UTF_8);
            assertFalse(content.isBlank(), "Store page must not be blank: " + docName);
            if (docName.endsWith(".html")) {
                assertFalse(content.contains("<details>"),
                        "CurseForge strips <details>; keep " + docName + " clean English-only");
            } else {
                assertTrue(content.contains("<details>"),
                        "Store page should include collapsed Russian section: " + docName);
            }

            String activeContent = content.replaceAll("(?s)<!--.*?-->", "");
            Matcher imgRef = DOC_IMAGE_PATH.matcher(activeContent);
            int refCount = 0;
            while (imgRef.find()) {
                refCount++;
                String relImg = imgRef.group();
                Path target = repoRoot.resolve(relImg);
                assertTrue(Files.isRegularFile(target), docName + " references missing image: " + relImg);
                if (docName.endsWith(".html")) {
                    assertTrue(relImg.startsWith("docs/images/curseforge/"),
                            docName + " must only embed <=840px assets from docs/images/curseforge/, found: " + relImg);
                    int actualWidth = readPngWidth(target);
                    assertTrue(actualWidth <= 840,
                            docName + " embeds " + relImg + " with actual width " + actualWidth
                                    + " px (> 840 px CurseForge safe limit)");
                }
            }
            assertTrue(refCount > 0, docName + " must reference at least one image in docs/images/");

            if (docName.endsWith(".html")) {
                Matcher widthMatcher = HTML_IMG_WIDTH.matcher(content);
                while (widthMatcher.find()) {
                    int width = Integer.parseInt(widthMatcher.group(1));
                    assertTrue(width <= 840, docName + " has <img> width " + width + " > CurseForge 840 px limit");
                }
            }
        }
    }

    @Test
    void releaseScriptsAndAllElevenWorkflowsExistAndParseCleanly() throws IOException {
        Path scriptsDir = repoRoot.resolve(".github/scripts");
        assertFalse(Files.exists(scriptsDir.resolve("__pycache__")),
                ".github/scripts/__pycache__ must not exist in workspace");

        for (String scriptName : List.of(
                "release-notes.sh",
                "curseforge-bukkit.sh",
                "hangar-upload.sh",
                "check-stores.py"
        )) {
            Path scriptPath = scriptsDir.resolve(scriptName);
            assertTrue(Files.isRegularFile(scriptPath), "Missing release script: " + scriptName);
            assertLfOnly(scriptPath);
            String content = Files.readString(scriptPath, StandardCharsets.UTF_8);
            assertFalse(content.isBlank(), "Release script must not be blank: " + scriptName);
            assertTrue(content.startsWith("#!/usr/bin/env "), "Script must have portable env shebang: " + scriptName);
        }

        Set<String> expectedWorkflows = new TreeSet<>(Set.of(
                "build.yml",
                "channels.yml",
                "check-stores.yml",
                "compat-26.yml",
                "compat-bukkit.yml",
                "ingame.yml",
                "modrinth-page.yml",
                "publish.yml",
                "release-notes.yml",
                "release.yml",
                "repo-about.yml"
        ));

        Path workflowsDir = repoRoot.resolve(".github/workflows");
        Set<String> actualWorkflows = new TreeSet<>();
        try (Stream<Path> list = Files.list(workflowsDir)) {
            list.filter(Files::isRegularFile)
                    .map(p -> p.getFileName().toString())
                    .forEach(actualWorkflows::add);
        }
        assertEquals(expectedWorkflows, actualWorkflows,
                ".github/workflows must contain the exact 11 Shamanalle workflow files");

        for (String workflowName : expectedWorkflows) {
            Path wfPath = workflowsDir.resolve(workflowName);
            assertLfOnly(wfPath);
            Map<String, Object> parsed = loadYamlMap(wfPath);
            assertTrue(parsed.get("name") instanceof String && !((String) parsed.get("name")).isBlank(),
                    "Workflow must define a non-blank 'name': " + workflowName);
            Map<String, Object> jobs = asMap(parsed.get("jobs"));
            assertNotNull(jobs, "Workflow must define 'jobs': " + workflowName);
            assertFalse(jobs.isEmpty(), "Workflow 'jobs' must not be empty: " + workflowName);
        }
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

        for (String relPath : expectedImages) {
            assertValidPng(repoRoot.resolve(relPath), -1, -1, ONE_MIB);
        }
    }

    @Test
    void changelogAdheresStrictlyToPlayerFacingPolicy() throws IOException {
        Path changelogPath = repoRoot.resolve("CHANGELOG.md");
        assertLfOnly(changelogPath);
        String changelog = Files.readString(changelogPath, StandardCharsets.UTF_8);
        assertTrue(changelog.contains("## [1.1.2]"), "CHANGELOG.md must contain a [1.1.2] release section");
        assertTrue(changelog.contains("## [1.1.1]"), "CHANGELOG.md must contain a [1.1.1] release section");
        assertTrue(changelog.contains("## [1.1.0]"), "CHANGELOG.md must contain a [1.1.0] release section");
        assertTrue(changelog.contains("## [1.0.0]"), "CHANGELOG.md must contain a [1.0.0] release section");
        int enIdx = changelog.indexOf("### English");
        int ruIdx = changelog.indexOf("### Русский");
        assertTrue(enIdx >= 0, "CHANGELOG.md must contain a '### English' section");
        assertTrue(ruIdx > enIdx, "CHANGELOG.md must contain a '### Русский' section after '### English'");
        assertTrue(changelog.contains("/rgblock"), "CHANGELOG.md should mention /rgblock for players");
        assertTrue(changelog.contains("/rgflags"), "CHANGELOG.md should mention /rgflags for players");

        List<String> disallowedInternalTerms = List.of(
                // Class names
                "AclEvaluator", "BlockCanonicalizer", "BukkitBlockCanonicalizer", "PermissionLimitResolver",
                "SqliteRuleStorage", "YamlRuleStorage", "RegionBlockAccessManager", "RegionFlagsMenuManager",
                "FlagsGuiConfig", "MinecraftTimeFormatter", "hasRuleAt",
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

    @Test
    void contributingIsBilingualEnglishAndRussian() throws IOException {
        Path contributingPath = repoRoot.resolve("CONTRIBUTING.md");
        assertTrue(Files.isRegularFile(contributingPath), "Missing CONTRIBUTING.md");
        assertLfOnly(contributingPath);
        String contributing = Files.readString(contributingPath, StandardCharsets.UTF_8);
        int enIdx = contributing.indexOf("## English");
        int ruIdx = contributing.indexOf("## Русский");
        assertTrue(enIdx >= 0, "CONTRIBUTING.md must contain a '## English' section");
        assertTrue(ruIdx > enIdx, "CONTRIBUTING.md must contain a '## Русский' section after '## English'");
    }

    private static byte[] assertValidPng(Path path, int expectedWidth, int expectedHeight, int maxExclusiveBytes)
            throws IOException {
        assertTrue(Files.isRegularFile(path), "Missing PNG file: " + repoRoot.relativize(path));
        byte[] bytes = Files.readAllBytes(path);
        assertTrue(bytes.length >= 24, "PNG too small to contain IHDR: " + repoRoot.relativize(path));
        assertTrue(bytes.length < maxExclusiveBytes,
                "PNG exceeds size limit (" + bytes.length + " >= " + maxExclusiveBytes + "): " + repoRoot.relativize(path));
        for (int i = 0; i < PNG_SIGNATURE.length; i++) {
            assertEquals(PNG_SIGNATURE[i], bytes[i], "Invalid PNG signature in " + repoRoot.relativize(path));
        }
        assertEquals('I', bytes[12], "Missing IHDR chunk in " + repoRoot.relativize(path));
        assertEquals('H', bytes[13], "Missing IHDR chunk in " + repoRoot.relativize(path));
        assertEquals('D', bytes[14], "Missing IHDR chunk in " + repoRoot.relativize(path));
        assertEquals('R', bytes[15], "Missing IHDR chunk in " + repoRoot.relativize(path));

        ByteBuffer dims = ByteBuffer.wrap(bytes, 16, 8);
        int width = dims.getInt();
        int height = dims.getInt();
        assertTrue(width > 0 && height > 0, "Invalid PNG dimensions (" + width + "x" + height + ") in " + path);
        if (expectedWidth > 0) {
            assertEquals(expectedWidth, width, "Unexpected PNG width in " + repoRoot.relativize(path));
        }
        if (expectedHeight > 0) {
            assertEquals(expectedHeight, height, "Unexpected PNG height in " + repoRoot.relativize(path));
        }
        return bytes;
    }

    private static int readPngWidth(Path path) throws IOException {
        byte[] bytes = assertValidPng(path, -1, -1, ONE_MIB);
        return ByteBuffer.wrap(bytes, 16, 4).getInt();
    }

    private static void assertLfOnly(Path path) throws IOException {
        byte[] bytes = Files.readAllBytes(path);
        for (int i = 0; i < bytes.length - 1; i++) {
            if (bytes[i] == '\r' && bytes[i + 1] == '\n') {
                assertFalse(true, "Expected LF line endings (found CRLF) in " + repoRoot.relativize(path));
            }
        }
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

    private static List<?> loadYamlList(Path path) throws IOException {
        Yaml yaml = new Yaml(new SafeConstructor(new LoaderOptions()));
        try (Reader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
            Object parsed = yaml.load(reader);
            List<?> list = asList(parsed);
            assertNotNull(list, "Expected YAML/JSON list at top level of " + path);
            return list;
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
