package com.kasper.regionblockacl.common.storage;

import com.kasper.regionblockacl.common.model.AccessMode;
import com.kasper.regionblockacl.common.model.BlockCoord;
import com.kasper.regionblockacl.common.model.BlockRule;
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import org.yaml.snakeyaml.DumperOptions;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;
import org.yaml.snakeyaml.representer.Representer;

/**
 * Atomic YAML-backed {@link RuleStorage} implementation using SnakeYAML.
 */
public final class YamlRuleStorage implements RuleStorage {

    private final Path yamlPath;
    private final Object lock = new Object();
    private final Map<BlockCoord, BlockRule> cache = new LinkedHashMap<>();

    public YamlRuleStorage(Path yamlPath) {
        this.yamlPath = Objects.requireNonNull(yamlPath, "yamlPath");
    }

    @Override
    public void init() throws IOException {
        synchronized (lock) {
            Path parent = yamlPath.toAbsolutePath().getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            cache.clear();
            for (BlockRule rule : readFromDisk()) {
                cache.put(rule.coord(), rule);
            }
        }
    }

    @Override
    public List<BlockRule> loadAll() throws IOException {
        synchronized (lock) {
            List<BlockRule> loaded = readFromDisk();
            cache.clear();
            for (BlockRule rule : loaded) {
                cache.put(rule.coord(), rule);
            }
            return loaded;
        }
    }

    @Override
    public void saveRule(BlockRule rule) throws IOException {
        Objects.requireNonNull(rule, "rule");
        synchronized (lock) {
            cache.put(rule.coord(), rule);
            writeAtomically(cache.values());
        }
    }

    @Override
    public void deleteRule(BlockCoord coord) throws IOException {
        Objects.requireNonNull(coord, "coord");
        synchronized (lock) {
            if (cache.remove(coord) != null) {
                writeAtomically(cache.values());
            }
        }
    }

    @Override
    public void deleteRegion(String world, String regionId) throws IOException {
        Objects.requireNonNull(world, "world");
        Objects.requireNonNull(regionId, "regionId");
        String targetWorld = world.toLowerCase(Locale.ROOT);
        String targetRegion = regionId.toLowerCase(Locale.ROOT);
        synchronized (lock) {
            boolean removed = cache.entrySet().removeIf(entry ->
                    entry.getValue().world().equals(targetWorld)
                            && entry.getValue().regionId().equals(targetRegion));
            if (removed) {
                writeAtomically(cache.values());
            }
        }
    }

    @Override
    public void saveAll(Collection<BlockRule> rules) throws IOException {
        Objects.requireNonNull(rules, "rules");
        synchronized (lock) {
            cache.clear();
            for (BlockRule rule : rules) {
                if (rule != null) {
                    cache.put(rule.coord(), rule);
                }
            }
            writeAtomically(cache.values());
        }
    }

    @Override
    public void close() {
        // Stateless file storage; nothing to close.
    }

    private List<BlockRule> readFromDisk() throws IOException {
        if (!Files.isRegularFile(yamlPath)) {
            return List.of();
        }
        Yaml yaml = createYaml();
        Object rawRoot;
        try (Reader reader = Files.newBufferedReader(yamlPath, StandardCharsets.UTF_8)) {
            rawRoot = yaml.load(reader);
        } catch (RuntimeException ex) {
            throw new IOException("Failed to parse YAML rule storage at " + yamlPath, ex);
        }
        if (!(rawRoot instanceof Map<?, ?> rootMap)) {
            return List.of();
        }
        Object regionsObj = rootMap.get("regions");
        if (!(regionsObj instanceof Map<?, ?> worldsMap)) {
            return List.of();
        }

        List<BlockRule> out = new ArrayList<>();
        for (Map.Entry<?, ?> worldEntry : worldsMap.entrySet()) {
            if (worldEntry.getKey() == null || !(worldEntry.getValue() instanceof Map<?, ?> regionsMap)) {
                continue;
            }
            String worldName = String.valueOf(worldEntry.getKey());
            if (worldName.isBlank()) {
                continue;
            }
            for (Map.Entry<?, ?> regionEntry : regionsMap.entrySet()) {
                if (regionEntry.getKey() == null || !(regionEntry.getValue() instanceof Map<?, ?> coordsMap)) {
                    continue;
                }
                String regionId = String.valueOf(regionEntry.getKey());
                if (regionId.isBlank()) {
                    continue;
                }
                for (Map.Entry<?, ?> coordEntry : coordsMap.entrySet()) {
                    if (coordEntry.getKey() == null || !(coordEntry.getValue() instanceof Map<?, ?> dataMap)) {
                        continue;
                    }
                    BlockCoord coord = BlockCoord.parseKey(worldName, String.valueOf(coordEntry.getKey()));
                    if (coord == null) {
                        continue;
                    }
                    AccessMode mode = AccessMode.fromName(asString(dataMap.get("mode")));
                    if (mode == null) {
                        continue;
                    }
                    String material = asString(dataMap.get("material"));
                    UUID setBy = parseUuidSafe(asString(dataMap.get("setBy")));
                    long updatedAt = asLong(dataMap.get("updatedAt"), System.currentTimeMillis());
                    Set<UUID> trusted = parseTrustedList(dataMap.get("trusted"));
                    out.add(new BlockRule(
                            coord.world(),
                            regionId,
                            coord.x(),
                            coord.y(),
                            coord.z(),
                            mode,
                            material,
                            setBy,
                            updatedAt,
                            trusted
                    ));
                }
            }
        }
        return out;
    }

    private void writeAtomically(Collection<BlockRule> rules) throws IOException {
        Path parent = yamlPath.toAbsolutePath().getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }

        Map<String, Map<String, Map<String, Map<String, Object>>>> regionsTree = new TreeMap<>();
        List<BlockRule> sorted = new ArrayList<>(rules);
        sorted.sort((a, b) -> a.coord().compareTo(b.coord()));

        for (BlockRule rule : sorted) {
            Map<String, Object> node = new LinkedHashMap<>();
            node.put("mode", rule.mode().name());
            node.put("material", rule.materialName());
            if (rule.setBy() != null) {
                node.put("setBy", rule.setBy().toString());
            }
            node.put("updatedAt", rule.updatedAtMs());
            if (!rule.trustedPlayers().isEmpty()) {
                List<String> trustedList = new ArrayList<>(rule.trustedPlayers().size());
                for (UUID uid : rule.trustedPlayers()) {
                    trustedList.add(uid.toString());
                }
                node.put("trusted", trustedList);
            }
            regionsTree
                    .computeIfAbsent(rule.world(), k -> new TreeMap<>())
                    .computeIfAbsent(rule.regionId(), k -> new LinkedHashMap<>())
                    .put(rule.coord().serializeKey(), node);
        }

        Map<String, Object> root = new LinkedHashMap<>();
        root.put("regions", regionsTree);

        Path tempPath = yamlPath.resolveSibling(yamlPath.getFileName().toString() + ".tmp");
        Yaml yaml = createYaml();
        try (Writer writer = Files.newBufferedWriter(tempPath, StandardCharsets.UTF_8)) {
            yaml.dump(root, writer);
        }

        try {
            Files.move(tempPath, yamlPath, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException ignored) {
            Files.move(tempPath, yamlPath, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private static Yaml createYaml() {
        LoaderOptions loaderOptions = new LoaderOptions();
        DumperOptions dumperOptions = new DumperOptions();
        dumperOptions.setDefaultFlowStyle(DumperOptions.FlowStyle.BLOCK);
        dumperOptions.setIndent(2);
        dumperOptions.setPrettyFlow(false);
        return new Yaml(new SafeConstructor(loaderOptions), new Representer(dumperOptions), dumperOptions, loaderOptions);
    }

    private static String asString(Object value) {
        return value == null ? null : String.valueOf(value);
    }

    private static long asLong(Object value, long fallback) {
        if (value instanceof Number n) {
            return n.longValue();
        }
        if (value != null) {
            try {
                return Long.parseLong(String.valueOf(value));
            } catch (NumberFormatException ignored) {
                return fallback;
            }
        }
        return fallback;
    }

    private static UUID parseUuidSafe(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return UUID.fromString(raw.trim());
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }

    private static Set<UUID> parseTrustedList(Object obj) {
        if (!(obj instanceof List<?> list) || list.isEmpty()) {
            return Set.of();
        }
        LinkedHashSet<UUID> out = new LinkedHashSet<>(list.size());
        for (Object item : list) {
            UUID uid = parseUuidSafe(asString(item));
            if (uid != null) {
                out.add(uid);
            }
        }
        return out;
    }
}
