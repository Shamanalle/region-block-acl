package com.kasper.regionblockacl.acl;

import com.kasper.regionblockacl.RegionBlockAclPlugin;
import com.kasper.regionblockacl.api.BlockRuleChangeEvent;
import com.kasper.regionblockacl.api.RegionBlockAclAPI;
import com.kasper.regionblockacl.common.acl.AccessContext;
import com.kasper.regionblockacl.common.acl.AccessDecision;
import com.kasper.regionblockacl.common.acl.AclEvaluator;
import com.kasper.regionblockacl.common.canonical.BlockCanonicalizer;
import com.kasper.regionblockacl.common.limit.PermissionLimitResolver;
import com.kasper.regionblockacl.common.model.AccessMode;
import com.kasper.regionblockacl.common.model.BlockCoord;
import com.kasper.regionblockacl.common.model.BlockRule;
import com.kasper.regionblockacl.common.policy.WorldRegionPolicy;
import com.kasper.regionblockacl.common.storage.RuleStorage;
import com.kasper.regionblockacl.common.storage.RuleStorageType;
import com.kasper.regionblockacl.common.storage.SqliteRuleStorage;
import com.kasper.regionblockacl.common.storage.YamlRuleStorage;
import com.kasper.regionblockacl.config.LangManager;
import com.kasper.regionblockacl.config.PluginConfig;
import com.kasper.regionblockacl.integration.ShopCompatibilityService;
import com.kasper.regionblockacl.platform.ChatUi;
import com.kasper.regionblockacl.platform.FoliaScheduler;
import com.kasper.regionblockacl.platform.PlatformUi;
import com.kasper.regionblockacl.platform.UiText;
import com.kasper.regionblockacl.platform.VersionCompat;
import com.kasper.regionblockacl.platform.WorldGuardCompat;
import com.sk89q.worldedit.math.BlockVector3;
import com.sk89q.worldguard.LocalPlayer;
import com.sk89q.worldguard.bukkit.event.block.BreakBlockEvent;
import com.sk89q.worldguard.bukkit.event.block.UseBlockEvent;
import com.sk89q.worldguard.protection.ApplicableRegionSet;
import com.sk89q.worldguard.protection.managers.RegionManager;
import com.sk89q.worldguard.protection.regions.ProtectedRegion;
import java.io.IOException;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.DoubleChest;
import org.bukkit.block.data.Bisected;
import org.bukkit.block.data.type.Chest;
import org.bukkit.block.data.type.Door;
import org.bukkit.block.data.type.Hopper;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.entity.minecart.HopperMinecart;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockFromToEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryMoveItemEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTakeLecternBookEvent;
import org.bukkit.event.world.WorldSaveEvent;
import org.bukkit.inventory.BlockInventoryHolder;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.permissions.PermissionAttachmentInfo;

/**
 * Core per-block ACL manager, WorldGuard & anti-bypass event listener, {@code /rgblock} command handler,
 * interactive 54-slot GUI controller, and {@link RegionBlockAclAPI} implementation.
 */
public final class RegionBlockAccessManager implements Listener, CommandExecutor, TabCompleter, RegionBlockAclAPI {

    private static final int[] LIST_INNER_SLOTS = {
            10, 11, 12, 13, 14, 15, 16,
            19, 20, 21, 22, 23, 24, 25,
            28, 29, 30, 31, 32, 33, 34,
            37, 38, 39, 40, 41, 42, 43
    };

    private static final Method INV_GET_HOLDER_NO_SNAPSHOT = findMethod(Inventory.class, "getHolder", boolean.class);
    private static final Method DC_LEFT_NO_SNAPSHOT = findMethod(DoubleChest.class, "getLeftSide", boolean.class);
    private static final Method DC_RIGHT_NO_SNAPSHOT = findMethod(DoubleChest.class, "getRightSide", boolean.class);

    private record PendingClear(String regionKey, long expiresAtMs) {
    }

    private final RegionBlockAclPlugin plugin;
    private final ShopCompatibilityService shopService;
    private final WhitelistGuiManager whitelistGuiManager;

    private final Map<BlockCoord, BlockRule> rulesByCoord = new ConcurrentHashMap<>();
    private final Map<BlockCoord, BlockRule> preservedPolicyRules = new ConcurrentHashMap<>();
    private final Map<String, Set<BlockCoord>> coordsByRegionKey = new ConcurrentHashMap<>();
    private final Set<BlockCoord> dirtyUpserts = ConcurrentHashMap.newKeySet();
    private final Set<BlockCoord> dirtyDeletes = ConcurrentHashMap.newKeySet();
    private final Map<UUID, Long> editModeExpiresMs = new ConcurrentHashMap<>();
    private final Map<UUID, Long> highlightUntilMs = new ConcurrentHashMap<>();
    private final Map<UUID, BlockCoord> focusedHighlightCoord = new ConcurrentHashMap<>();
    private final Map<UUID, Long> denyMsgCooldownMs = new ConcurrentHashMap<>();
    private final Map<UUID, PendingClear> clearConfirmations = new ConcurrentHashMap<>();

    private final Object storageLock = new Object();
    private final Object saveTaskLock = new Object();
    private final AtomicLong modGen = new AtomicLong(0L);

    private volatile RuleStorage storage;
    private volatile boolean initialLoadSucceeded = false;
    private volatile long savedGen = 0L;
    private volatile FoliaScheduler.CancellableTask saveDebounceTask;
    private volatile FoliaScheduler.CancellableTask particleTask;

    public RegionBlockAccessManager(RegionBlockAclPlugin plugin, ShopCompatibilityService shopService) {
        this.plugin = plugin;
        this.shopService = shopService;
        this.whitelistGuiManager = new WhitelistGuiManager(plugin, this);
    }

    public WhitelistGuiManager getWhitelistGuiManager() {
        return whitelistGuiManager;
    }

    public int getRuleCount() {
        return rulesByCoord.size();
    }

    public void start() {
        initStorageAndLoad();
        if (particleTask != null) {
            particleTask.cancel();
        }
        particleTask = plugin.getScheduler().runGlobalTimer(this::tickParticlesAndModes, 10L, 10L);
    }

    public void shutdown() {
        if (particleTask != null) {
            particleTask.cancel();
            particleTask = null;
        }
        cancelSaveTask();
        if (hasUnsavedChanges()) {
            saveRulesNow();
        }
        closeStorage();
        whitelistGuiManager.shutdown();
        editModeExpiresMs.clear();
        highlightUntilMs.clear();
        focusedHighlightCoord.clear();
        denyMsgCooldownMs.clear();
        clearConfirmations.clear();
    }

    public void reload() {
        cancelSaveTask();
        if (hasUnsavedChanges()) {
            saveRulesNow();
        }
        closeStorage();
        shopService.resetHooks();
        initStorageAndLoad();
    }

    // ==================== Persistence ====================

    private void initStorageAndLoad() {
        synchronized (storageLock) {
            PluginConfig cfg = plugin.getPluginConfig();
            Path dataDir = plugin.getDataFolder().toPath();
            RuleStorage nextStorage = cfg.getStorageType() == RuleStorageType.YAML
                    ? new YamlRuleStorage(dataDir.resolve(cfg.getYamlFile()))
                    : new SqliteRuleStorage(dataDir.resolve(cfg.getSqliteFile()));
            try {
                nextStorage.init();
                this.storage = nextStorage;
            } catch (IOException ex) {
                plugin.getLogger().warning("Failed to initialize " + cfg.getStorageType()
                        + " storage (" + ex.getMessage() + "); falling back to YAML.");
                YamlRuleStorage fallback = new YamlRuleStorage(dataDir.resolve(cfg.getYamlFile()));
                try {
                    fallback.init();
                } catch (IOException fallbackEx) {
                    plugin.getLogger().severe("Failed to initialize fallback YAML storage: " + fallbackEx.getMessage());
                }
                this.storage = fallback;
            }

            rulesByCoord.clear();
            preservedPolicyRules.clear();
            coordsByRegionKey.clear();
            dirtyUpserts.clear();
            dirtyDeletes.clear();
            modGen.set(0L);
            savedGen = 0L;
            initialLoadSucceeded = false;

            try {
                List<BlockRule> loaded = this.storage.loadAll();
                if (loaded.isEmpty()
                        && cfg.getStorageType() == RuleStorageType.SQLITE
                        && this.storage instanceof SqliteRuleStorage) {
                    Path fallbackYaml = dataDir.resolve(cfg.getYamlFile());
                    if (Files.isRegularFile(fallbackYaml)) {
                        try (YamlRuleStorage yamlBackup = new YamlRuleStorage(fallbackYaml)) {
                            yamlBackup.init();
                            List<BlockRule> recovered = yamlBackup.loadAll();
                            if (!recovered.isEmpty()) {
                                this.storage.saveAll(recovered);
                                loaded = recovered;
                                plugin.getLogger().info("Recovered " + recovered.size()
                                        + " block ACL rule(s) from fallback YAML into SQLite.");
                            }
                        } catch (IOException recoveryEx) {
                            plugin.getLogger().warning("Could not read fallback YAML storage during SQLite startup: "
                                    + recoveryEx.getMessage());
                        }
                    }
                }
                for (BlockRule rule : loaded) {
                    if (cfg.isWorldAllowed(rule.world()) && !cfg.isRegionBlocked(rule.regionId())) {
                        putRuleInMemory(rule);
                    } else {
                        preservedPolicyRules.put(rule.coord(), rule);
                    }
                }
                dirtyUpserts.clear();
                dirtyDeletes.clear();
                initialLoadSucceeded = true;
                plugin.getLogger().info("Loaded " + rulesByCoord.size() + " block ACL rule(s) via " + cfg.getStorageType()
                        + (preservedPolicyRules.isEmpty() ? "." : " (" + preservedPolicyRules.size() + " preserved in disabled worlds/regions)."));
            } catch (IOException ex) {
                plugin.getLogger().severe("Failed to load block ACL rules (existing database rows will be preserved safely): "
                        + ex.getMessage());
            }
        }
    }

    private void closeStorage() {
        synchronized (storageLock) {
            if (storage != null) {
                try {
                    storage.close();
                } catch (IOException ex) {
                    plugin.getLogger().warning("Failed to close rule storage: " + ex.getMessage());
                } finally {
                    storage = null;
                }
            }
        }
    }

    private boolean hasUnsavedChanges() {
        return modGen.get() > savedGen;
    }

    private void cancelSaveTask() {
        synchronized (saveTaskLock) {
            if (saveDebounceTask != null) {
                saveDebounceTask.cancel();
                saveDebounceTask = null;
            }
        }
    }

    private void putRuleInMemory(BlockRule rule) {
        BlockCoord coord = rule.coord();
        preservedPolicyRules.remove(coord);
        BlockRule previous = rulesByCoord.put(coord, rule);
        if (previous != null && !previous.regionKey().equals(rule.regionKey())) {
            removeFromRegionIndex(previous);
        }
        coordsByRegionKey.computeIfAbsent(rule.regionKey(), k -> ConcurrentHashMap.newKeySet()).add(coord);
        dirtyDeletes.remove(coord);
        dirtyUpserts.add(coord);
    }

    private void removeFromRegionIndex(BlockRule rule) {
        Set<BlockCoord> set = coordsByRegionKey.get(rule.regionKey());
        if (set != null) {
            set.remove(rule.coord());
            if (set.isEmpty()) {
                coordsByRegionKey.remove(rule.regionKey());
            }
        }
    }

    private void removeRuleInternal(BlockCoord coord) {
        BlockRule removed = rulesByCoord.remove(coord);
        if (removed != null) {
            removeFromRegionIndex(removed);
            dirtyUpserts.remove(coord);
            dirtyDeletes.add(coord);
            markDirty();
        }
    }

    private void markDirty() {
        modGen.incrementAndGet();
        scheduleDebouncedSave();
    }

    private void scheduleDebouncedSave() {
        synchronized (saveTaskLock) {
            if (saveDebounceTask != null || !plugin.isEnabled()) {
                return;
            }
            saveDebounceTask = plugin.getScheduler().runAsyncLater(() -> {
                synchronized (saveTaskLock) {
                    saveDebounceTask = null;
                }
                if (hasUnsavedChanges()) {
                    saveRulesNow();
                    if (hasUnsavedChanges() && plugin.isEnabled()) {
                        scheduleDebouncedSave();
                    }
                }
            }, 10L);
        }
    }

    private void flushUnsavedAsync() {
        if (!hasUnsavedChanges() || !plugin.isEnabled()) {
            return;
        }
        cancelSaveTask();
        plugin.getScheduler().runAsync(() -> {
            if (hasUnsavedChanges()) {
                saveRulesNow();
            }
        });
    }

    private void saveRulesNow() {
        synchronized (storageLock) {
            if (storage == null) {
                return;
            }
            long targetGen = modGen.get();
            if (!initialLoadSucceeded) {
                // Initial load failed: never run destructive saveAll() that could wipe existing rows on disk.
                Set<BlockCoord> upserts = new HashSet<>(dirtyUpserts);
                Set<BlockCoord> deletes = new HashSet<>(dirtyDeletes);
                try {
                    for (BlockCoord coord : deletes) {
                        if (!rulesByCoord.containsKey(coord)) {
                            storage.deleteRule(coord);
                        }
                        dirtyDeletes.remove(coord);
                    }
                    for (BlockCoord coord : upserts) {
                        BlockRule rule = rulesByCoord.get(coord);
                        if (rule != null) {
                            storage.saveRule(rule);
                        }
                        dirtyUpserts.remove(coord);
                    }
                    savedGen = targetGen;
                } catch (IOException ex) {
                    plugin.getLogger().warning("Failed to incrementally persist block ACL rules: " + ex.getMessage());
                }
                return;
            }
            List<BlockRule> snapshot = new ArrayList<>(rulesByCoord.size() + preservedPolicyRules.size());
            snapshot.addAll(rulesByCoord.values());
            for (BlockRule preserved : preservedPolicyRules.values()) {
                if (!rulesByCoord.containsKey(preserved.coord())) {
                    snapshot.add(preserved);
                }
            }
            try {
                storage.saveAll(snapshot);
                dirtyUpserts.clear();
                dirtyDeletes.clear();
                savedGen = targetGen;
            } catch (IOException ex) {
                plugin.getLogger().warning("Failed to persist block ACL rules: " + ex.getMessage());
            }
        }
    }

    // ==================== Permissions & Limits ====================

    private Map<String, Boolean> collectPlayerPermissions(Player player) {
        if (player == null) {
            return Map.of();
        }
        Map<String, Boolean> perms = new HashMap<>();
        for (PermissionAttachmentInfo info : player.getEffectivePermissions()) {
            if (info.getPermission() != null) {
                perms.put(info.getPermission().toLowerCase(Locale.ROOT), info.getValue());
            }
        }
        // Also capture dynamically evaluated core nodes (e.g. wildcards or default: true in plugin.yml)
        for (String core : new String[]{
                PermissionLimitResolver.PERM_USE,
                PermissionLimitResolver.PERM_BYPASS,
                PermissionLimitResolver.PERM_ADMIN,
                PermissionLimitResolver.PERM_UNLIMITED
        }) {
            if (player.isPermissionSet(core) || player.hasPermission(core)) {
                perms.put(core, player.hasPermission(core));
            }
        }
        return perms;
    }

    public boolean hasAdminBypass(Player player) {
        if (player == null) {
            return false;
        }
        return player.isOp()
                || player.hasPermission(PermissionLimitResolver.PERM_BYPASS)
                || player.hasPermission(PermissionLimitResolver.PERM_ADMIN);
    }

    public boolean hasFeatureAccess(Player player) {
        if (player == null) {
            return false;
        }
        return PermissionLimitResolver.hasFeatureAccess(collectPlayerPermissions(player), player.isOp());
    }

    public int getPlayerBlockLimit(Player player) {
        if (player == null) {
            return 0;
        }
        PluginConfig cfg = plugin.getPluginConfig();
        return PermissionLimitResolver.resolve(
                collectPlayerPermissions(player),
                player.isOp(),
                cfg.getDefaultLimit(),
                cfg.getUnlimitedValue()
        );
    }

    // ==================== WorldGuard Helpers ====================

    private List<ProtectedRegion> sortedRegionsAt(Location loc) {
        if (loc == null || loc.getWorld() == null) {
            return List.of();
        }
        RegionManager rm = WorldGuardCompat.getRegionManager(loc.getWorld());
        if (rm == null) {
            return List.of();
        }
        PluginConfig cfg = plugin.getPluginConfig();
        ApplicableRegionSet set = rm.getApplicableRegions(
                BlockVector3.at(loc.getBlockX(), loc.getBlockY(), loc.getBlockZ()));
        List<ProtectedRegion> list = new ArrayList<>();
        for (ProtectedRegion r : set) {
            if (!cfg.isRegionBlocked(r.getId())) {
                list.add(r);
            }
        }
        list.sort(Comparator.comparingInt(ProtectedRegion::getPriority).reversed());
        return list;
    }

    ProtectedRegion findEditableRegionAt(Player player, Location loc) {
        List<ProtectedRegion> candidates = sortedRegionsAt(loc);
        if (candidates.isEmpty()) {
            return null;
        }
        boolean bypass = hasAdminBypass(player);
        LocalPlayer lp = WorldGuardCompat.wrapPlayer(player);
        if (lp == null && !bypass) {
            return null;
        }
        for (ProtectedRegion region : candidates) {
            if (bypass || WorldGuardCompat.isOwner(region, player, lp)) {
                return region;
            }
        }
        return null;
    }

    private boolean hasForeignHigherRegion(Block block, BlockRule rule, LocalPlayer lp) {
        List<ProtectedRegion> regions = sortedRegionsAt(block.getLocation());
        if (regions.isEmpty()) {
            return false;
        }
        ProtectedRegion ruleRegion = null;
        for (ProtectedRegion r : regions) {
            if (r.getId().equalsIgnoreCase(rule.regionId())) {
                ruleRegion = r;
                break;
            }
        }
        if (ruleRegion == null) {
            return true;
        }
        for (ProtectedRegion r : regions) {
            if (!r.getId().equalsIgnoreCase(ruleRegion.getId())
                    && r.getPriority() >= ruleRegion.getPriority()
                    && !r.isOwner(lp)
                    && !r.isMember(lp)) {
                return true;
            }
        }
        return false;
    }

    boolean isInsideRegion(World world, String regionId, Block block) {
        if (world == null || regionId == null || block == null) {
            return false;
        }
        RegionManager rm = WorldGuardCompat.getRegionManager(world);
        ProtectedRegion region = WorldGuardCompat.findRegionCaseInsensitive(rm, regionId);
        return region != null && region.contains(BlockVector3.at(block.getX(), block.getY(), block.getZ()));
    }

    private boolean haveSameRegionContext(Block a, Block b) {
        if (a == null || b == null || !a.getWorld().equals(b.getWorld())) {
            return false;
        }
        List<ProtectedRegion> ra = sortedRegionsAt(a.getLocation());
        List<ProtectedRegion> rb = sortedRegionsAt(b.getLocation());
        if (ra.isEmpty() || ra.size() != rb.size()) {
            return false;
        }
        for (int i = 0; i < ra.size(); i++) {
            if (!ra.get(i).getId().equalsIgnoreCase(rb.get(i).getId())) {
                return false;
            }
        }
        return true;
    }

    boolean canManageRegion(Player player, World world, String regionId) {
        if (player == null || world == null || regionId == null) {
            return false;
        }
        if (hasAdminBypass(player)) {
            return true;
        }
        RegionManager rm = WorldGuardCompat.getRegionManager(world);
        ProtectedRegion region = WorldGuardCompat.findRegionCaseInsensitive(rm, regionId);
        if (region == null) {
            return false;
        }
        LocalPlayer lp = WorldGuardCompat.wrapPlayer(player);
        return WorldGuardCompat.isOwner(region, player, lp);
    }

    boolean canUseRgblockInContext(Player player, boolean sendFeedback) {
        if (player == null) {
            return false;
        }
        LangManager lang = plugin.getLangManager();
        PlatformUi ui = plugin.getPlatformUi();
        if (!WorldGuardCompat.isAvailable()) {
            if (sendFeedback) {
                ui.sendMessage(player, ChatUi.text(lang.raw("common.worldguard-unavailable"), ChatUi.CORAL));
            }
            return false;
        }
        if (!plugin.getPluginConfig().isWorldAllowed(player.getWorld().getName())) {
            if (sendFeedback) {
                ui.sendMessage(player, ChatUi.text(lang.raw("common.world-disabled"), ChatUi.CORAL));
            }
            return false;
        }
        if (!hasFeatureAccess(player)) {
            if (sendFeedback) {
                ui.sendMessage(player, ChatUi.text(lang.raw("common.no-permission"), ChatUi.CORAL));
            }
            return false;
        }
        return true;
    }

    boolean isShopArea(Block rawBlock) {
        return shopService.isShopArea(rawBlock, getPhysicalBlocks(rawBlock));
    }

    public boolean isConfigurableBlock(Block rawBlock) {
        if (rawBlock == null || rawBlock.getWorld() == null) {
            return false;
        }
        WorldRegionPolicy policy = plugin.getPluginConfig().getWorldRegionPolicy();
        if (!policy.isWorldAllowed(rawBlock.getWorld().getName())) {
            return false;
        }
        Material type = rawBlock.getType();
        if (VersionCompat.isExcludedByTag(type) || policy.isMaterialBlocked(type.name())) {
            return false;
        }
        if (Tag.BEDS.isTagged(type)
                && !policy.isBedAllowedInEnvironment(rawBlock.getWorld().getEnvironment() == World.Environment.NORMAL)) {
            return false;
        }
        if (isShopArea(rawBlock)) {
            return false;
        }
        return VersionCompat.isInteractableBlock(type)
                || Tag.PRESSURE_PLATES.isTagged(type)
                || type == Material.TRIPWIRE
                || type == Material.TRIPWIRE_HOOK;
    }

    private List<Block> getPhysicalBlocks(Block rawBlock) {
        return BukkitBlockCanonicalizer.getPhysicalBlocks(rawBlock, this::haveSameRegionContext);
    }

    private BlockRule syncRuleMaterial(BlockRule rule, Material currentType) {
        String currentName = currentType.name();
        if (currentName.equalsIgnoreCase(rule.materialName())) {
            return rule;
        }
        BlockRule updated = rule.withMaterial(currentName);
        putRuleInMemory(updated);
        markDirty();
        return updated;
    }

    BlockRule lookupValidRule(Block rawBlock) {
        if (rawBlock == null || rawBlock.getWorld() == null) {
            return null;
        }
        if (!rawBlock.getWorld().isChunkLoaded(rawBlock.getX() >> 4, rawBlock.getZ() >> 4)) {
            return rulesByCoord.get(BukkitBlockCanonicalizer.toCoord(rawBlock));
        }
        Block canon = canonicalize(rawBlock);
        if (canon == null) {
            return null;
        }
        BlockCoord coord = BukkitBlockCanonicalizer.toCoord(canon);
        BlockRule rule = rulesByCoord.get(coord);
        if (rule == null) {
            return null;
        }
        Material curType = canon.getType();
        if (VersionCompat.isExcludedByTag(curType)
                || !BlockCanonicalizer.isCompatibleMaterial(rule.materialName(), curType.name())) {
            removeRuleInternal(coord);
            return null;
        }
        RegionManager rm = WorldGuardCompat.getRegionManager(canon.getWorld());
        if (rm == null) {
            return null;
        }
        ProtectedRegion region = WorldGuardCompat.findRegionCaseInsensitive(rm, rule.regionId());
        if (region == null || !region.contains(BlockVector3.at(canon.getX(), canon.getY(), canon.getZ()))) {
            // Never permanently delete rules on a transient WorldGuard reload or region-manager gap;
            // treat the rule as inactive until the region is present and contains the block.
            return null;
        }
        return syncRuleMaterial(rule, curType);
    }

    private List<BlockRule> getActiveRulesInRegion(World world, String regionId) {
        String key = BlockRule.makeRegionKey(world.getName(), regionId);
        Set<BlockCoord> coords = coordsByRegionKey.get(key);
        if (coords == null || coords.isEmpty()) {
            return List.of();
        }
        RegionManager rm = WorldGuardCompat.getRegionManager(world);
        if (rm == null) {
            return List.of();
        }
        ProtectedRegion region = WorldGuardCompat.findRegionCaseInsensitive(rm, regionId);
        if (region == null) {
            return List.of();
        }
        List<BlockRule> out = new ArrayList<>();
        Set<BlockCoord> seen = new HashSet<>();
        for (BlockCoord coord : new ArrayList<>(coords)) {
            BlockRule r = rulesByCoord.get(coord);
            if (r == null) {
                coords.remove(coord);
                continue;
            }
            if (!region.contains(BlockVector3.at(r.x(), r.y(), r.z()))) {
                continue;
            }
            if (world.isChunkLoaded(r.x() >> 4, r.z() >> 4)) {
                Block block = world.getBlockAt(r.x(), r.y(), r.z());
                Block canon = canonicalize(block);
                if (canon != null && !BukkitBlockCanonicalizer.toCoord(canon).equals(coord)) {
                    BlockCoord canonCoord = BukkitBlockCanonicalizer.toCoord(canon);
                    if (!rulesByCoord.containsKey(canonCoord)
                            && BlockCanonicalizer.isCompatibleMaterial(r.materialName(), canon.getType().name())
                            && isInsideRegion(world, r.regionId(), canon)) {
                        rekeyRule(r, canon);
                        BlockRule moved = rulesByCoord.get(canonCoord);
                        if (moved != null && seen.add(canonCoord)) {
                            out.add(moved);
                        }
                    } else {
                        removeRuleInternal(coord);
                    }
                    continue;
                }
                Material cur = block.getType();
                if (VersionCompat.isExcludedByTag(cur)
                        || !BlockCanonicalizer.isCompatibleMaterial(r.materialName(), cur.name())) {
                    removeRuleInternal(coord);
                    continue;
                }
                r = syncRuleMaterial(r, cur);
            }
            if (seen.add(r.coord())) {
                out.add(r);
            }
        }
        out.sort(Comparator.comparing(BlockRule::coord));
        return out;
    }

    // ==================== RegionBlockAclAPI Implementation ====================

    @Override
    public Optional<BlockRule> getRule(Block block) {
        return Optional.ofNullable(lookupValidRule(block));
    }

    @Override
    public boolean hasRuleAt(Block block) {
        if (block == null) {
            return false;
        }
        if (rulesByCoord.containsKey(BukkitBlockCanonicalizer.toCoord(block))) {
            return true;
        }
        Block canon = canonicalize(block);
        return canon != null && rulesByCoord.containsKey(BukkitBlockCanonicalizer.toCoord(canon));
    }

    @Override
    public Optional<BlockRule> getRule(BlockCoord coord) {
        return coord == null ? Optional.empty() : Optional.ofNullable(rulesByCoord.get(coord));
    }

    @Override
    public List<BlockRule> getRegionRules(World world, String regionId) {
        if (world == null || regionId == null || regionId.isBlank()) {
            return List.of();
        }
        return Collections.unmodifiableList(getActiveRulesInRegion(world, regionId));
    }

    @Override
    public Boolean evaluateAccess(Player player, Block rawBlock) {
        if (player == null || rawBlock == null) {
            return null;
        }
        if (hasAdminBypass(player)) {
            return Boolean.TRUE;
        }
        BlockRule rule = lookupValidRule(rawBlock);
        if (rule == null) {
            return null;
        }
        RegionManager rm = WorldGuardCompat.getRegionManager(rawBlock.getWorld());
        if (rm == null) {
            return null;
        }
        ProtectedRegion region = WorldGuardCompat.findRegionCaseInsensitive(rm, rule.regionId());
        if (region == null) {
            return null;
        }
        LocalPlayer lp = WorldGuardCompat.wrapPlayer(player);
        boolean isOwner = WorldGuardCompat.isOwner(region, player, lp);
        boolean isMember = WorldGuardCompat.isMemberOrOwner(region, player, lp);
        boolean foreignHigher = !isMember && lp != null && hasForeignHigherRegion(rawBlock, rule, lp);

        AccessContext ctx = AccessContext.builder()
                .playerId(player.getUniqueId())
                .adminBypass(false)
                .regionOwner(isOwner)
                .regionMember(isMember)
                .foreignHigherPriorityRegion(foreignHigher)
                .protectLecternBooks(plugin.getPluginConfig().isProtectLecternBooksFromGuests())
                .build();
        return AclEvaluator.evaluateExplicitAccess(rule, ctx);
    }

    @Override
    public Block canonicalize(Block rawBlock) {
        return BukkitBlockCanonicalizer.canonicalize(rawBlock, this::haveSameRegionContext);
    }

    @Override
    public boolean setRule(Block rawBlock, String regionId, AccessMode mode, UUID actor, Collection<UUID> trustedPlayers) {
        if (rawBlock == null || regionId == null || regionId.isBlank() || mode == null) {
            return false;
        }
        Block canon = canonicalize(rawBlock);
        if (canon == null) {
            return false;
        }
        BlockCoord coord = BukkitBlockCanonicalizer.toCoord(canon);
        BlockRule existing = rulesByCoord.get(coord);
        Set<UUID> trusted = trustedPlayers != null
                ? new LinkedHashSet<>(trustedPlayers)
                : (existing != null ? existing.trustedPlayers() : Set.of());

        BlockRule nextRule = new BlockRule(
                canon.getWorld().getName(),
                regionId.toLowerCase(Locale.ROOT),
                canon.getX(),
                canon.getY(),
                canon.getZ(),
                mode,
                canon.getType().name(),
                actor,
                System.currentTimeMillis(),
                trusted
        );
        Player actorPlayer = actor != null ? Bukkit.getPlayer(actor) : null;
        BlockRuleChangeEvent.ChangeAction action = existing == null
                ? BlockRuleChangeEvent.ChangeAction.SET
                : BlockRuleChangeEvent.ChangeAction.UPDATE;
        if (!fireChangeEvent(action, nextRule.world(), nextRule.regionId(), coord, existing, nextRule, actorPlayer)) {
            return false;
        }
        putRuleInMemory(nextRule);
        markDirty();
        return true;
    }

    @Override
    public boolean removeRule(Block rawBlock) {
        if (rawBlock == null) {
            return false;
        }
        Block canon = canonicalize(rawBlock);
        if (canon == null) {
            return false;
        }
        BlockCoord coord = BukkitBlockCanonicalizer.toCoord(canon);
        BlockRule existing = rulesByCoord.get(coord);
        if (existing == null) {
            return false;
        }
        if (!fireChangeEvent(BlockRuleChangeEvent.ChangeAction.REMOVE,
                existing.world(), existing.regionId(), coord, existing, null, null)) {
            return false;
        }
        removeRuleInternal(coord);
        return true;
    }

    boolean addTrustedPlayer(Player actor, Block canon, String regionId, UUID targetId) {
        BlockCoord coord = BukkitBlockCanonicalizer.toCoord(canon);
        BlockRule existing = lookupValidRule(canon);
        if (existing == null) {
            List<BlockRule> currentInRegion = getActiveRulesInRegion(canon.getWorld(), regionId);
            int limit = getPlayerBlockLimit(actor);
            if (!hasAdminBypass(actor) && currentInRegion.size() >= limit) {
                plugin.getPlatformUi().sendMessage(actor, ChatUi.text(plugin.getLangManager().raw(
                        "block.limit-reached",
                        "region", regionId,
                        "count", String.valueOf(currentInRegion.size()),
                        "limit", String.valueOf(limit)
                ), ChatUi.CORAL));
                VersionCompat.playSound(actor, "minecraft:entity.villager.no", 0.7f, 1.0f);
                return false;
            }
            BlockRule created = new BlockRule(
                    canon.getWorld().getName(),
                    regionId,
                    canon.getX(),
                    canon.getY(),
                    canon.getZ(),
                    AccessMode.WHITELIST,
                    canon.getType().name(),
                    actor.getUniqueId(),
                    System.currentTimeMillis(),
                    Set.of(targetId)
            );
            if (!fireChangeEvent(BlockRuleChangeEvent.ChangeAction.WHITELIST_UPDATE,
                    created.world(), created.regionId(), coord, null, created, actor)) {
                return false;
            }
            putRuleInMemory(created);
            markDirty();
            spawnBlockParticlesForPlayer(actor, canon, created.mode());
            return true;
        }

        BlockRule updated = existing.withMode(AccessMode.WHITELIST, actor.getUniqueId(), System.currentTimeMillis())
                .withAddedTrust(targetId, System.currentTimeMillis());
        if (!fireChangeEvent(BlockRuleChangeEvent.ChangeAction.WHITELIST_UPDATE,
                updated.world(), updated.regionId(), coord, existing, updated, actor)) {
            return false;
        }
        putRuleInMemory(updated);
        markDirty();
        spawnBlockParticlesForPlayer(actor, canon, updated.mode());
        return true;
    }

    boolean removeTrustedPlayer(Player actor, Block canon, String regionId, UUID targetId) {
        BlockCoord coord = BukkitBlockCanonicalizer.toCoord(canon);
        BlockRule existing = lookupValidRule(canon);
        if (existing == null || !existing.isTrusted(targetId)) {
            return false;
        }
        BlockRule updated = existing.withRemovedTrust(targetId, System.currentTimeMillis());
        if (!fireChangeEvent(BlockRuleChangeEvent.ChangeAction.WHITELIST_UPDATE,
                updated.world(), regionId, coord, existing, updated, actor)) {
            return false;
        }
        putRuleInMemory(updated);
        markDirty();
        return true;
    }

    private boolean fireChangeEvent(
            BlockRuleChangeEvent.ChangeAction action,
            String world,
            String regionId,
            BlockCoord coord,
            BlockRule previous,
            BlockRule next,
            Player actor
    ) {
        BlockRuleChangeEvent event = new BlockRuleChangeEvent(action, world, regionId, coord, previous, next, actor);
        Bukkit.getPluginManager().callEvent(event);
        return !event.isCancelled();
    }

    // ==================== WorldGuard Access & Anti-Bypass Interception ====================

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onUseBlock(UseBlockEvent event) {
        World world = event.getWorld();
        if (world == null || !plugin.getPluginConfig().isWorldAllowed(world.getName())) {
            return;
        }
        Player player = event.getCause().getFirstPlayer();
        if (player == null || hasAdminBypass(player)) {
            return;
        }
        List<Block> blocks = event.getBlocks();
        if (blocks == null || blocks.isEmpty()) {
            return;
        }

        LocalPlayer localPlayer = WorldGuardCompat.wrapPlayer(player);
        if (localPlayer == null) {
            return;
        }
        RegionManager rm = WorldGuardCompat.getRegionManager(world);
        if (rm == null) {
            return;
        }
        boolean protectLectern = plugin.getPluginConfig().isProtectLecternBooksFromGuests();
        boolean lecternTake = event.getOriginalEvent() instanceof PlayerTakeLecternBookEvent;
        boolean sneakRmb = event.getOriginalEvent() instanceof PlayerInteractEvent pie
                && pie.getAction() == Action.RIGHT_CLICK_BLOCK
                && pie.getPlayer().isSneaking();

        boolean grantAllow = false;
        LangManager lang = plugin.getLangManager();

        for (Block block : blocks) {
            BlockRule rule = lookupValidRule(block);
            if (rule == null || isShopArea(block)) {
                continue;
            }
            ProtectedRegion region = WorldGuardCompat.findRegionCaseInsensitive(rm, rule.regionId());
            if (region == null) {
                continue;
            }
            boolean isOwner = WorldGuardCompat.isOwner(region, player, localPlayer);
            boolean isMember = WorldGuardCompat.isMemberOrOwner(region, player, localPlayer);
            boolean foreignHigher = !isMember && hasForeignHigherRegion(block, rule, localPlayer);

            AccessContext ctx = AccessContext.builder()
                    .playerId(player.getUniqueId())
                    .adminBypass(false)
                    .regionOwner(isOwner)
                    .regionMember(isMember)
                    .foreignHigherPriorityRegion(foreignHigher)
                    .sneakingRightClick(sneakRmb)
                    .lecternBookTake(lecternTake)
                    .protectLecternBooks(protectLectern)
                    .build();

            AccessDecision decision = AclEvaluator.evaluateUse(rule, ctx);
            if (decision == AccessDecision.DENY) {
                event.setResult(Event.Result.DENY);
                if (lecternTake && protectLectern && !isMember
                        && (rule.mode() == AccessMode.ALLOW_ALL || rule.mode() == AccessMode.WHITELIST)) {
                    sendDebouncedDeny(player, lang.raw("block.deny-lectern-steal"));
                } else {
                    String denyKey = switch (rule.mode()) {
                        case OWNER_ONLY -> "block.deny-owner-only";
                        case DENY_GUESTS -> "block.deny-guests";
                        case WHITELIST -> "block.deny-whitelist";
                        case ALLOW_ALL -> "block.deny-lectern-steal";
                    };
                    sendDebouncedDeny(player, lang.raw(denyKey));
                }
                return;
            } else if (decision == AccessDecision.ALLOW) {
                grantAllow = true;
            }
        }

        if (grantAllow && event.getResult() != Event.Result.DENY) {
            event.setResult(Event.Result.ALLOW);
        }
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onBreakBlock(BreakBlockEvent event) {
        World world = event.getWorld();
        if (world == null || !plugin.getPluginConfig().isWorldAllowed(world.getName())) {
            return;
        }
        Player player = event.getCause().getFirstPlayer();
        if (player == null || hasAdminBypass(player)) {
            return;
        }
        List<Block> blocks = event.getBlocks();
        if (blocks == null || blocks.isEmpty()) {
            return;
        }
        RegionManager rm = WorldGuardCompat.getRegionManager(world);
        LocalPlayer localPlayer = WorldGuardCompat.wrapPlayer(player);

        for (Block block : blocks) {
            if (isProtectedOwnerLockedBreak(block, rm, localPlayer, player)
                    || isSupportingOwnerLocked(block, rm, localPlayer, player)) {
                event.setResult(Event.Result.DENY);
                sendDebouncedDeny(player, plugin.getLangManager().raw("block.deny-break"));
                return;
            }
        }
    }

    private boolean isProtectedOwnerLockedBreak(Block block, RegionManager rm, LocalPlayer lp, Player player) {
        BlockRule rule = lookupValidRule(block);
        if (rule == null) {
            return false;
        }
        ProtectedRegion region = WorldGuardCompat.findRegionCaseInsensitive(rm, rule.regionId());
        if (region == null) {
            return false;
        }
        boolean isOwner = WorldGuardCompat.isOwner(region, player, lp);
        return !AclEvaluator.canBreakBlock(rule, false, isOwner);
    }

    private boolean isSupportingOwnerLocked(Block candidateSupport, RegionManager rm, LocalPlayer lp, Player player) {
        World world = candidateSupport.getWorld();
        for (BlockFace face : BukkitBlockCanonicalizer.ALL_FACES) {
            int nx = candidateSupport.getX() + face.getModX();
            int nz = candidateSupport.getZ() + face.getModZ();
            if (!world.isChunkLoaded(nx >> 4, nz >> 4)) {
                continue;
            }
            Block neighbor = candidateSupport.getRelative(face);
            if (!BukkitBlockCanonicalizer.isSupportedByFace(neighbor, face)) {
                continue;
            }
            BlockRule rule = lookupValidRule(neighbor);
            if (rule == null || !AclEvaluator.isOwnerLockedMode(rule.mode())) {
                continue;
            }
            if (lp == null && player == null) {
                return true;
            }
            ProtectedRegion region = WorldGuardCompat.findRegionCaseInsensitive(rm, rule.regionId());
            if (region != null && !WorldGuardCompat.isOwner(region, player, lp)) {
                return true;
            }
        }
        return false;
    }

    private boolean isOwnerLockedBlockOrSupport(Block block) {
        if (block == null) {
            return false;
        }
        BlockRule direct = lookupValidRule(block);
        if (AclEvaluator.isProtectedFromExplosionOrLiquid(direct)) {
            return true;
        }
        return isSupportingOwnerLocked(block, null, null, null);
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onBlockFromTo(BlockFromToEvent event) {
        Block to = event.getToBlock();
        if (to == null || !plugin.getPluginConfig().isWorldAllowed(to.getWorld().getName())) {
            return;
        }
        BlockRule rule = lookupValidRule(to);
        if (AclEvaluator.isProtectedFromExplosionOrLiquid(rule)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onPlayerBucketEmpty(PlayerBucketEmptyEvent event) {
        Block target = event.getBlock();
        if (target == null || !plugin.getPluginConfig().isWorldAllowed(target.getWorld().getName())) {
            return;
        }
        Player player = event.getPlayer();
        if (hasAdminBypass(player)) {
            return;
        }
        BlockRule rule = lookupValidRule(target);
        if (AclEvaluator.isProtectedFromExplosionOrLiquid(rule)
                && !isOwnerOfRule(player, target.getWorld(), rule)) {
            event.setCancelled(true);
            sendDebouncedDeny(player, plugin.getLangManager().raw("block.deny-liquid"));
        }
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onEntityExplodeProtect(EntityExplodeEvent event) {
        protectExplosion(event.blockList());
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onBlockExplodeProtect(BlockExplodeEvent event) {
        protectExplosion(event.blockList());
    }

    private void protectExplosion(List<Block> blocks) {
        if (blocks == null || blocks.isEmpty()) {
            return;
        }
        blocks.removeIf(this::isOwnerLockedBlockOrSupport);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBlockPlace(BlockPlaceEvent event) {
        Block placed = event.getBlockPlaced();
        if (!plugin.getPluginConfig().isWorldAllowed(placed.getWorld().getName())) {
            return;
        }
        Material type = placed.getType();
        Player player = event.getPlayer();
        boolean bypass = hasAdminBypass(player);
        LangManager lang = plugin.getLangManager();
        PlatformUi ui = plugin.getPlatformUi();

        if (type == Material.HOPPER && !bypass) {
            Block above = placed.getRelative(BlockFace.UP);
            BlockRule aboveRule = lookupValidRule(above);
            if (AclEvaluator.isProtectedFromHopperPlace(aboveRule, false, isOwnerOfRule(player, above.getWorld(), aboveRule))) {
                event.setCancelled(true);
                ui.sendMessage(player, ChatUi.text(lang.raw("block.deny-hopper-under"), ChatUi.CORAL));
                return;
            }
            if (placed.getBlockData() instanceof Hopper hopperData) {
                Block into = placed.getRelative(hopperData.getFacing());
                BlockRule intoRule = lookupValidRule(into);
                if (AclEvaluator.isProtectedFromHopperPlace(intoRule, false, isOwnerOfRule(player, into.getWorld(), intoRule))) {
                    event.setCancelled(true);
                    ui.sendMessage(player, ChatUi.text(lang.raw("block.deny-hopper-into"), ChatUi.CORAL));
                    return;
                }
            }
        }

        // Minecraft 26.4+ Jukebox Playlists pull music discs directly from a chest or Copper Chest above.
        if (type == Material.JUKEBOX && !bypass) {
            Block above = placed.getRelative(BlockFace.UP);
            if (BukkitBlockCanonicalizer.isChestMaterial(above.getType())) {
                BlockRule aboveRule = lookupValidRule(above);
                if (AclEvaluator.isProtectedFromHopperPlace(aboveRule, false, isOwnerOfRule(player, above.getWorld(), aboveRule))) {
                    event.setCancelled(true);
                    ui.sendMessage(player, ChatUi.text(lang.raw("block.deny-jukebox-under"), ChatUi.CORAL));
                    return;
                }
            }
        }

        if (BukkitBlockCanonicalizer.isChestMaterial(type)) {
            if (!bypass) {
                for (BlockFace face : BukkitBlockCanonicalizer.HORIZONTAL_FACES) {
                    Block neighbor = placed.getRelative(face);
                    if (!BukkitBlockCanonicalizer.canChestsMerge(type, neighbor.getType())) {
                        continue;
                    }
                    BlockRule rule = lookupValidRule(neighbor);
                    if (rule == null) {
                        continue;
                    }
                    boolean isOwner = isOwnerOfRule(player, neighbor.getWorld(), rule);
                    boolean isMember = isMemberOfRule(player, neighbor.getWorld(), rule);
                    boolean insideRegion = isInsideRegion(neighbor.getWorld(), rule.regionId(), placed);
                    if (!AclEvaluator.canAttachAdjacentBlock(rule, false, isOwner, isMember, insideRegion)) {
                        event.setCancelled(true);
                        if (AclEvaluator.isOwnerLockedMode(rule.mode()) && !isOwner) {
                            ui.sendMessage(player, ChatUi.text(lang.raw("block.deny-attach-chest-owner"), ChatUi.CORAL));
                        } else if (rule.mode() == AccessMode.DENY_GUESTS && !isMember) {
                            ui.sendMessage(player, ChatUi.text(lang.raw("block.deny-attach-chest-protected"), ChatUi.CORAL));
                        } else {
                            ui.sendMessage(player, ChatUi.text(lang.raw("block.deny-expand-chest"), ChatUi.CORAL));
                        }
                        return;
                    }
                }
            }
            plugin.getScheduler().runAtLocation(placed.getLocation(), () -> reconcileChestRuleAfterMerge(placed));
        }

        if (placed.getBlockData() instanceof Door doorPlaced && doorPlaced.getHalf() == Bisected.Half.BOTTOM) {
            BlockFace partnerDir = doorPlaced.getHinge() == Door.Hinge.LEFT
                    ? BukkitBlockCanonicalizer.rotateClockWise(doorPlaced.getFacing())
                    : BukkitBlockCanonicalizer.rotateCounterClockWise(doorPlaced.getFacing());
            Block neighbor = placed.getRelative(partnerDir);
            if (BukkitBlockCanonicalizer.canDoorsPair(type, neighbor.getType())
                    && neighbor.getBlockData() instanceof Door nd
                    && nd.getHalf() == Bisected.Half.BOTTOM
                    && nd.getFacing() == doorPlaced.getFacing()
                    && nd.getHinge() != doorPlaced.getHinge()) {
                BlockRule rule = lookupValidRule(neighbor);
                if (rule != null && !bypass) {
                    boolean isOwner = isOwnerOfRule(player, neighbor.getWorld(), rule);
                    boolean isMember = isMemberOfRule(player, neighbor.getWorld(), rule);
                    boolean insideRegion = isInsideRegion(neighbor.getWorld(), rule.regionId(), placed);
                    if (!AclEvaluator.canAttachAdjacentBlock(rule, false, isOwner, isMember, insideRegion)) {
                        event.setCancelled(true);
                        if (AclEvaluator.isOwnerLockedMode(rule.mode()) && !isOwner) {
                            ui.sendMessage(player, ChatUi.text(lang.raw("block.deny-attach-door-owner"), ChatUi.CORAL));
                        } else if (rule.mode() == AccessMode.DENY_GUESTS && !isMember) {
                            ui.sendMessage(player, ChatUi.text(lang.raw("block.deny-attach-door-protected"), ChatUi.CORAL));
                        } else {
                            ui.sendMessage(player, ChatUi.text(lang.raw("block.deny-expand-door"), ChatUi.CORAL));
                        }
                        return;
                    }
                }
                plugin.getScheduler().runAtLocation(placed.getLocation(), () -> reconcileDoubleDoorAfterMerge(placed));
            }
        }
    }

    private void reconcileChestRuleAfterMerge(Block placed) {
        if (!(placed.getBlockData() instanceof Chest chest) || chest.getType() == Chest.Type.SINGLE) {
            return;
        }
        Block partner = BukkitBlockCanonicalizer.findDoubleChestPartner(placed, chest);
        if (partner == null) {
            return;
        }
        BlockRule rule = rulesByCoord.get(BukkitBlockCanonicalizer.toCoord(partner));
        if (rule == null) {
            return;
        }
        Block canon = canonicalize(placed);
        if (canon != null
                && !BukkitBlockCanonicalizer.toCoord(canon).equals(rule.coord())
                && isInsideRegion(canon.getWorld(), rule.regionId(), canon)) {
            rekeyRule(rule, canon);
        }
    }

    private void reconcileDoubleDoorAfterMerge(Block placed) {
        Block bottom = BukkitBlockCanonicalizer.resolveBisectedBottom(placed);
        if (bottom == null || !(bottom.getBlockData() instanceof Door door) || door.getHalf() != Bisected.Half.BOTTOM) {
            return;
        }
        Block partner = BukkitBlockCanonicalizer.findDoubleDoorPartner(bottom, door, this::haveSameRegionContext);
        if (partner == null) {
            return;
        }
        BlockRule partnerRule = rulesByCoord.get(BukkitBlockCanonicalizer.toCoord(partner));
        if (partnerRule == null) {
            return;
        }
        Block canon = canonicalize(bottom);
        if (canon != null
                && !BukkitBlockCanonicalizer.toCoord(canon).equals(partnerRule.coord())
                && isInsideRegion(canon.getWorld(), partnerRule.regionId(), canon)) {
            rekeyRule(partnerRule, canon);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onInventoryMoveItem(InventoryMoveItemEvent event) {
        boolean involvesMinecart = isHopperMinecart(event.getInitiator())
                || isHopperMinecart(event.getSource())
                || isHopperMinecart(event.getDestination());
        if (hasProtectedInventoryRule(event.getSource(), involvesMinecart)
                || hasProtectedInventoryRule(event.getDestination(), involvesMinecart)) {
            event.setCancelled(true);
        }
    }

    private static boolean isHopperMinecart(Inventory inv) {
        return getHolderSafe(inv) instanceof HopperMinecart;
    }

    private boolean hasProtectedInventoryRule(Inventory inv, boolean involvesMinecart) {
        InventoryHolder holder = getHolderSafe(inv);
        if (holder instanceof DoubleChest dc) {
            InventoryHolder left = getDoubleChestSideSafe(dc, true);
            if (left instanceof BlockInventoryHolder bih
                    && AclEvaluator.isProtectedFromHopperMove(lookupValidRule(bih.getBlock()), involvesMinecart)) {
                return true;
            }
            InventoryHolder right = getDoubleChestSideSafe(dc, false);
            if (right instanceof BlockInventoryHolder bih
                    && AclEvaluator.isProtectedFromHopperMove(lookupValidRule(bih.getBlock()), involvesMinecart)) {
                return true;
            }
            return false;
        }
        if (holder instanceof BlockInventoryHolder bih) {
            return AclEvaluator.isProtectedFromHopperMove(lookupValidRule(bih.getBlock()), involvesMinecart);
        }
        return false;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPistonExtend(BlockPistonExtendEvent event) {
        for (Block block : event.getBlocks()) {
            if (AclEvaluator.isProtectedFromPiston(lookupValidRule(block))
                    || isSupportingOwnerLocked(block, null, null, null)) {
                event.setCancelled(true);
                return;
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPistonRetract(BlockPistonRetractEvent event) {
        for (Block block : event.getBlocks()) {
            if (AclEvaluator.isProtectedFromPiston(lookupValidRule(block))
                    || isSupportingOwnerLocked(block, null, null, null)) {
                event.setCancelled(true);
                return;
            }
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockBreakCleanup(BlockBreakEvent event) {
        cleanupBrokenBlock(event.getBlock(), Set.of());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onEntityExplodeCleanup(EntityExplodeEvent event) {
        cleanupExplodedBlocks(event.blockList());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockExplodeCleanup(BlockExplodeEvent event) {
        cleanupExplodedBlocks(event.blockList());
    }

    private void cleanupExplodedBlocks(List<Block> blocks) {
        if (blocks == null || blocks.isEmpty()) {
            return;
        }
        Set<BlockCoord> destroyed = new HashSet<>(blocks.size());
        for (Block b : blocks) {
            destroyed.add(BukkitBlockCanonicalizer.toCoord(b));
        }
        for (Block b : blocks) {
            cleanupBrokenBlock(b, destroyed);
        }
    }

    private void cleanupBrokenBlock(Block block, Set<BlockCoord> alsoDestroyed) {
        if (block == null) {
            return;
        }
        if (block.getBlockData() instanceof Chest chest && chest.getType() != Chest.Type.SINGLE) {
            Block partner = BukkitBlockCanonicalizer.findDoubleChestPartner(block, chest);
            Block canon = canonicalize(block);
            if (canon != null && partner != null && !alsoDestroyed.contains(BukkitBlockCanonicalizer.toCoord(partner))) {
                BlockRule existing = rulesByCoord.get(BukkitBlockCanonicalizer.toCoord(canon));
                if (existing != null) {
                    if (BukkitBlockCanonicalizer.toCoord(canon).equals(BukkitBlockCanonicalizer.toCoord(block))) {
                        rekeyRule(existing, partner);
                    }
                    return;
                }
            }
        }
        Block bottom = BukkitBlockCanonicalizer.resolveBisectedBottom(block);
        if (bottom != null && bottom.getBlockData() instanceof Door door && door.getHalf() == Bisected.Half.BOTTOM) {
            Block partner = BukkitBlockCanonicalizer.findDoubleDoorPartner(bottom, door, this::haveSameRegionContext);
            Block canon = canonicalize(bottom);
            if (canon != null && partner != null && !alsoDestroyed.contains(BukkitBlockCanonicalizer.toCoord(partner))) {
                BlockRule existing = rulesByCoord.get(BukkitBlockCanonicalizer.toCoord(canon));
                if (existing != null) {
                    if (BukkitBlockCanonicalizer.toCoord(canon).equals(BukkitBlockCanonicalizer.toCoord(bottom))) {
                        rekeyRule(existing, partner);
                    }
                    return;
                }
            }
        }
        Block canon = canonicalize(block);
        if (canon != null) {
            BlockCoord coord = BukkitBlockCanonicalizer.toCoord(canon);
            if (rulesByCoord.containsKey(coord)) {
                removeRuleInternal(coord);
            }
        }
    }

    private void rekeyRule(BlockRule existing, Block newAnchor) {
        removeRuleInternal(existing.coord());
        BlockRule moved = existing.rekeyed(
                newAnchor.getWorld().getName(),
                newAnchor.getX(),
                newAnchor.getY(),
                newAnchor.getZ(),
                newAnchor.getType().name(),
                System.currentTimeMillis()
        );
        putRuleInMemory(moved);
        markDirty();
    }

    private boolean isOwnerOfRule(Player player, World world, BlockRule rule) {
        if (player == null || world == null || rule == null) {
            return false;
        }
        if (hasAdminBypass(player)) {
            return true;
        }
        RegionManager rm = WorldGuardCompat.getRegionManager(world);
        ProtectedRegion region = WorldGuardCompat.findRegionCaseInsensitive(rm, rule.regionId());
        if (region == null) {
            return false;
        }
        LocalPlayer lp = WorldGuardCompat.wrapPlayer(player);
        return WorldGuardCompat.isOwner(region, player, lp);
    }

    private boolean isMemberOfRule(Player player, World world, BlockRule rule) {
        if (player == null || world == null || rule == null) {
            return false;
        }
        if (hasAdminBypass(player)) {
            return true;
        }
        RegionManager rm = WorldGuardCompat.getRegionManager(world);
        ProtectedRegion region = WorldGuardCompat.findRegionCaseInsensitive(rm, rule.regionId());
        if (region == null) {
            return false;
        }
        LocalPlayer lp = WorldGuardCompat.wrapPlayer(player);
        return WorldGuardCompat.isMemberOrOwner(region, player, lp);
    }

    private void sendDebouncedDeny(Player player, String message) {
        long cooldown = plugin.getPluginConfig().getDenyMessageCooldownMs();
        long now = System.currentTimeMillis();
        Long prev = denyMsgCooldownMs.get(player.getUniqueId());
        if (cooldown > 0L && prev != null && now - prev < cooldown) {
            return;
        }
        denyMsgCooldownMs.put(player.getUniqueId(), now);
        plugin.getPlatformUi().sendMessage(player, ChatUi.text(message, ChatUi.CORAL));
    }

    // ==================== Interactive Edit Mode, Particles & /rgblock ====================

    public boolean isInEditMode(UUID uid) {
        Long until = editModeExpiresMs.get(uid);
        if (until == null) {
            return false;
        }
        if (System.currentTimeMillis() > until) {
            editModeExpiresMs.remove(uid);
            return false;
        }
        return true;
    }

    private void refreshEditSession(Player player) {
        long timeoutMs = plugin.getPluginConfig().getEditTimeoutSeconds() * 1000L;
        editModeExpiresMs.put(player.getUniqueId(), System.currentTimeMillis() + timeoutMs);
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        UUID uid = event.getPlayer().getUniqueId();
        editModeExpiresMs.remove(uid);
        highlightUntilMs.remove(uid);
        focusedHighlightCoord.remove(uid);
        denyMsgCooldownMs.remove(uid);
        clearConfirmations.remove(uid);
        if (hasUnsavedChanges()) {
            flushUnsavedAsync();
        }
    }

    @EventHandler
    public void onWorldSave(WorldSaveEvent event) {
        if (hasUnsavedChanges()) {
            flushUnsavedAsync();
        }
    }

    @EventHandler
    public void onWorldChange(PlayerChangedWorldEvent event) {
        UUID uid = event.getPlayer().getUniqueId();
        if (editModeExpiresMs.remove(uid) != null) {
            plugin.getPlatformUi().sendMessage(event.getPlayer(),
                    ChatUi.text(plugin.getLangManager().raw("block.edit-disabled-world-change"), ChatUi.GOLD));
        }
        highlightUntilMs.remove(uid);
        focusedHighlightCoord.remove(uid);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onEditInteract(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND || event.getAction() != Action.RIGHT_CLICK_BLOCK) {
            return;
        }
        Player player = event.getPlayer();
        if (!isInEditMode(player.getUniqueId())) {
            return;
        }
        Block rawBlock = event.getClickedBlock();
        if (rawBlock == null) {
            return;
        }
        event.setCancelled(true);
        if (!canUseRgblockInContext(player, true)) {
            editModeExpiresMs.remove(player.getUniqueId());
            return;
        }
        refreshEditSession(player);

        LangManager lang = plugin.getLangManager();
        PlatformUi ui = plugin.getPlatformUi();

        if (isShopArea(rawBlock)) {
            ui.sendMessage(player, ChatUi.text(lang.raw("block.shop-protected"), ChatUi.CORAL));
            VersionCompat.playSound(player, "minecraft:entity.villager.no", 0.7f, 1.0f);
            return;
        }
        if (!isConfigurableBlock(rawBlock)) {
            ui.sendMessage(player, ChatUi.text(lang.raw("block.not-configurable"), ChatUi.CORAL));
            VersionCompat.playSound(player, "minecraft:entity.villager.no", 0.7f, 1.0f);
            return;
        }
        ProtectedRegion region = findEditableRegionAt(player, rawBlock.getLocation());
        if (region == null) {
            ui.sendMessage(player, ChatUi.text(lang.raw("block.must-be-owner"), ChatUi.CORAL));
            VersionCompat.playSound(player, "minecraft:entity.villager.no", 0.7f, 1.0f);
            return;
        }

        Block canon = canonicalize(rawBlock);
        if (canon == null) {
            return;
        }
        String regionId = region.getId().toLowerCase(Locale.ROOT);
        if (!isInsideRegion(canon.getWorld(), regionId, canon)) {
            ui.sendMessage(player, ChatUi.text(lang.raw("block.double-block-outside-region"), ChatUi.CORAL));
            VersionCompat.playSound(player, "minecraft:entity.villager.no", 0.7f, 1.0f);
            return;
        }

        if (player.isSneaking()) {
            openBlockEditGui(player, canon, regionId);
            return;
        }

        cycleBlockRule(player, canon, regionId);
    }

    private void cycleBlockRule(Player player, Block canon, String regionId) {
        BlockRule existing = lookupValidRule(canon);
        AccessMode nextMode = existing == null ? AccessMode.ALLOW_ALL : existing.mode().nextInCycle();
        applyBlockRule(player, canon, regionId, nextMode, true);
    }

    private boolean applyBlockRule(Player player, Block canon, String regionId, AccessMode targetMode, boolean chatFeedback) {
        BlockCoord coord = BukkitBlockCanonicalizer.toCoord(canon);
        World world = canon.getWorld();
        LangManager lang = plugin.getLangManager();
        PlatformUi ui = plugin.getPlatformUi();

        if (targetMode == null) {
            BlockRule existing = rulesByCoord.get(coord);
            if (existing != null) {
                if (!fireChangeEvent(BlockRuleChangeEvent.ChangeAction.REMOVE,
                        existing.world(), existing.regionId(), coord, existing, null, player)) {
                    return false;
                }
                removeRuleInternal(coord);
            }
            if (chatFeedback) {
                ui.sendMessage(player, ChatUi.translatableBlock(canon.getType(), ChatUi.WHITE)
                        .append(" ", ChatUi.RAIL)
                        .append(lang.raw("block.rule-reset", "region", regionId), ChatUi.SAND));
                VersionCompat.playSound(player, "minecraft:ui.button.click", 0.7f, 0.9f);
            }
            return true;
        }

        BlockRule existing = rulesByCoord.get(coord);
        if (existing == null) {
            List<BlockRule> currentInRegion = getActiveRulesInRegion(world, regionId);
            int limit = getPlayerBlockLimit(player);
            if (!hasAdminBypass(player) && currentInRegion.size() >= limit) {
                ui.sendMessage(player, ChatUi.text(lang.raw(
                        "block.limit-reached",
                        "region", regionId,
                        "count", String.valueOf(currentInRegion.size()),
                        "limit", String.valueOf(limit)
                ), ChatUi.CORAL));
                VersionCompat.playSound(player, "minecraft:entity.villager.no", 0.7f, 1.0f);
                return false;
            }
        }

        Set<UUID> preservedTrust = existing != null ? existing.trustedPlayers() : Set.of();
        BlockRule nextRule = new BlockRule(
                world.getName(),
                regionId,
                canon.getX(),
                canon.getY(),
                canon.getZ(),
                targetMode,
                canon.getType().name(),
                player.getUniqueId(),
                System.currentTimeMillis(),
                preservedTrust
        );
        BlockRuleChangeEvent.ChangeAction action = existing == null
                ? BlockRuleChangeEvent.ChangeAction.SET
                : BlockRuleChangeEvent.ChangeAction.UPDATE;
        if (!fireChangeEvent(action, nextRule.world(), nextRule.regionId(), coord, existing, nextRule, player)) {
            return false;
        }

        putRuleInMemory(nextRule);
        markDirty();
        spawnBlockParticlesForPlayer(player, canon, targetMode);
        if (chatFeedback) {
            String modeTitle = modeTitle(targetMode);
            ui.sendMessage(player, ChatUi.translatableBlock(canon.getType(), ChatUi.WHITE)
                    .append(" · ", ChatUi.RAIL)
                    .append(lang.raw("block.rule-set", "coords", coord.coordsLabel(), "mode", modeTitle), modeColor(targetMode)));
            VersionCompat.playSound(player, "minecraft:block.note_block.pling", 0.75f, 1.35f);
        }
        return true;
    }

    private void tickParticlesAndModes() {
        long now = System.currentTimeMillis();
        FoliaScheduler scheduler = plugin.getScheduler();
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (scheduler.isFolia()) {
                scheduler.runForPlayer(player, () -> tickSinglePlayer(player, now));
            } else {
                tickSinglePlayer(player, now);
            }
        }
    }

    private void tickSinglePlayer(Player player, long now) {
        UUID uid = player.getUniqueId();
        boolean editing = isInEditMode(uid);
        Long hlUntil = highlightUntilMs.get(uid);
        boolean highlighting = hlUntil != null && now <= hlUntil;
        if (hlUntil != null && now > hlUntil) {
            highlightUntilMs.remove(uid);
            focusedHighlightCoord.remove(uid);
        }
        if (!editing && !highlighting) {
            return;
        }
        PluginConfig cfg = plugin.getPluginConfig();
        if (!cfg.isWorldAllowed(player.getWorld().getName())) {
            return;
        }

        if (editing) {
            plugin.getPlatformUi().sendActionBar(player,
                    ChatUi.text(plugin.getLangManager().raw("block.edit-actionbar"), ChatUi.MINT));
        }

        double focusedRadSq = cfg.getFocusedParticleRadius() * cfg.getFocusedParticleRadius();
        BlockCoord focused = highlighting ? focusedHighlightCoord.get(uid) : null;
        if (focused != null) {
            BlockRule rule = rulesByCoord.get(focused);
            if (rule != null && rule.world().equalsIgnoreCase(player.getWorld().getName())) {
                if (player.getWorld().isChunkLoaded(rule.x() >> 4, rule.z() >> 4)) {
                    Block anchor = player.getWorld().getBlockAt(rule.x(), rule.y(), rule.z());
                    if (anchor.getLocation().distanceSquared(player.getLocation()) <= focusedRadSq) {
                        spawnBlockParticlesForPlayer(player, anchor, rule.mode());
                    }
                }
            }
            return;
        }

        Location pLoc = player.getLocation();
        World playerWorld = player.getWorld();
        String worldName = playerWorld.getName().toLowerCase(Locale.ROOT);
        RegionManager rm = WorldGuardCompat.getRegionManager(playerWorld);
        double radSq = cfg.getParticleRadius() * cfg.getParticleRadius();
        for (BlockRule rule : rulesByCoord.values()) {
            if (!rule.world().equals(worldName)) {
                continue;
            }
            double dx = (rule.x() + 0.5) - pLoc.getX();
            double dy = (rule.y() + 0.5) - pLoc.getY();
            double dz = (rule.z() + 0.5) - pLoc.getZ();
            if ((dx * dx + dy * dy + dz * dz) > radSq) {
                continue;
            }
            if (!playerWorld.isChunkLoaded(rule.x() >> 4, rule.z() >> 4)) {
                continue;
            }
            if (rm != null) {
                ProtectedRegion reg = WorldGuardCompat.findRegionCaseInsensitive(rm, rule.regionId());
                if (reg == null || !reg.contains(BlockVector3.at(rule.x(), rule.y(), rule.z()))) {
                    continue;
                }
            }
            Block anchor = playerWorld.getBlockAt(rule.x(), rule.y(), rule.z());
            spawnBlockParticlesForPlayer(player, anchor, rule.mode());
        }
    }

    private void spawnBlockParticlesForPlayer(Player player, Block anchor, AccessMode mode) {
        if (player == null || anchor == null || mode == null) {
            return;
        }
        int[] rgb = modeParticleRgb(mode);
        for (Block b : getPhysicalBlocks(anchor)) {
            Location center = b.getLocation().add(0.5, 0.55, 0.5);
            VersionCompat.spawnDustParticle(player, center, 6, 0.35, 0.35, 0.35, rgb[0], rgb[1], rgb[2], 1.05f);
        }
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        LangManager lang = plugin.getLangManager();
        PlatformUi ui = plugin.getPlatformUi();
        if (!(sender instanceof Player player)) {
            ui.sendMessage(sender, ChatUi.text(lang.raw("common.players-only"), ChatUi.CORAL));
            return true;
        }
        if (!canUseRgblockInContext(player, true)) {
            return true;
        }

        String sub = args.length == 0 ? "toggle" : args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "on" -> enableEditMode(player);
            case "off" -> disableEditMode(player);
            case "toggle" -> {
                if (isInEditMode(player.getUniqueId())) {
                    disableEditMode(player);
                } else {
                    enableEditMode(player);
                }
            }
            case "list", "menu" -> {
                ProtectedRegion reg = findEditableRegionAt(player, player.getLocation());
                if (reg == null) {
                    ui.sendMessage(player, ChatUi.text(lang.raw("block.stand-in-region-list"), ChatUi.CORAL));
                    return true;
                }
                openRegionListGui(player, player.getWorld(), reg.getId().toLowerCase(Locale.ROOT), 0);
            }
            case "show" -> {
                int seconds = plugin.getPluginConfig().getHighlightDurationSeconds();
                highlightUntilMs.put(player.getUniqueId(), System.currentTimeMillis() + seconds * 1000L);
                focusedHighlightCoord.remove(player.getUniqueId());
                ui.sendMessage(player, ChatUi.text(
                        lang.raw("block.show-enabled", "seconds", String.valueOf(seconds)),
                        ChatUi.MINT
                ));
            }
            case "clear" -> handleClearCommand(player);
            case "trust" -> whitelistGuiManager.handleTrustCommand(player, args);
            case "help" -> sendHelpCard(player);
            default -> sendHelpCard(player);
        }
        return true;
    }

    private void enableEditMode(Player player) {
        refreshEditSession(player);
        LangManager lang = plugin.getLangManager();
        PlatformUi ui = plugin.getPlatformUi();
        int limit = getPlayerBlockLimit(player);
        int unlimitedSentinel = plugin.getPluginConfig().getUnlimitedValue();
        String limitDisplay = limit >= unlimitedSentinel
                ? lang.raw("common.unlimited")
                : lang.raw("block.edit-limit-value", "limit", String.valueOf(limit));

        ui.sendMessage(player, ChatUi.header(lang.raw("block.edit-enabled-title"), lang.raw("block.edit-enabled-subtitle")));
        ui.sendMessage(player, ChatUi.rail(lang.raw("block.edit-rmb-label"), lang.raw("block.edit-rmb-desc"), ChatUi.WHITE));
        ui.sendMessage(player, ChatUi.rail(lang.raw("block.edit-shift-rmb-label"), lang.raw("block.edit-shift-rmb-desc"), ChatUi.WHITE));
        ui.sendMessage(player, ChatUi.rail(lang.raw("block.edit-limit-label"), limitDisplay, ChatUi.GOLD));
        ui.sendMessage(player, ChatUi.actions(
                ChatUi.pillRun(lang.raw("block.btn-list"), ChatUi.CYAN, "/rgblock list", lang.raw("block.btn-list-hover")),
                ChatUi.pillRun(lang.raw("block.btn-off"), ChatUi.CORAL, "/rgblock off", lang.raw("block.btn-off-hover"))
        ));
    }

    private void disableEditMode(Player player) {
        editModeExpiresMs.remove(player.getUniqueId());
        plugin.getPlatformUi().sendMessage(player,
                ChatUi.text(plugin.getLangManager().raw("block.edit-disabled"), ChatUi.GOLD));
    }

    private void handleClearCommand(Player player) {
        LangManager lang = plugin.getLangManager();
        PlatformUi ui = plugin.getPlatformUi();
        ProtectedRegion reg = findEditableRegionAt(player, player.getLocation());
        if (reg == null) {
            ui.sendMessage(player, ChatUi.text(lang.raw("block.stand-in-region-clear"), ChatUi.CORAL));
            return;
        }
        String rId = reg.getId().toLowerCase(Locale.ROOT);
        List<BlockRule> rules = getActiveRulesInRegion(player.getWorld(), rId);
        if (rules.isEmpty()) {
            ui.sendMessage(player, ChatUi.text(lang.raw("block.no-rules-in-region", "region", rId), ChatUi.SAND));
            return;
        }
        String key = BlockRule.makeRegionKey(player.getWorld().getName(), rId);
        long now = System.currentTimeMillis();
        int confirmSec = plugin.getPluginConfig().getClearConfirmSeconds();
        PendingClear pending = clearConfirmations.get(player.getUniqueId());
        if (pending == null || !pending.regionKey().equals(key) || now > pending.expiresAtMs()) {
            clearConfirmations.put(player.getUniqueId(), new PendingClear(key, now + confirmSec * 1000L));
            ui.sendMessage(player, ChatUi.text(lang.raw(
                    "block.clear-confirm",
                    "seconds", String.valueOf(confirmSec),
                    "count", String.valueOf(rules.size()),
                    "region", rId
            ), ChatUi.GOLD));
            return;
        }
        clearConfirmations.remove(player.getUniqueId());
        if (!fireChangeEvent(BlockRuleChangeEvent.ChangeAction.CLEAR_REGION,
                player.getWorld().getName().toLowerCase(Locale.ROOT), rId, null, null, null, player)) {
            return;
        }
        for (BlockRule r : rules) {
            removeRuleInternal(r.coord());
        }
        ui.sendMessage(player, ChatUi.text(lang.raw(
                "block.clear-done",
                "count", String.valueOf(rules.size()),
                "region", rId
        ), ChatUi.MINT));
    }

    private void sendHelpCard(Player player) {
        LangManager lang = plugin.getLangManager();
        PlatformUi ui = plugin.getPlatformUi();
        ui.sendMessage(player, ChatUi.header(lang.raw("block.help-title"), "/rgblock"));
        ui.sendMessage(player, ChatUi.helpLine("/rgblock", lang.raw("block.help-toggle"),
                lang.raw("common.hover-suggest", "command", "/rgblock")));
        ui.sendMessage(player, ChatUi.helpLine("/rgblock list", lang.raw("block.help-list"),
                lang.raw("common.hover-suggest", "command", "/rgblock list")));
        ui.sendMessage(player, ChatUi.helpLine("/rgblock show", lang.raw("block.help-show"),
                lang.raw("common.hover-suggest", "command", "/rgblock show")));
        ui.sendMessage(player, ChatUi.helpLine("/rgblock clear", lang.raw("block.help-clear"),
                lang.raw("common.hover-suggest", "command", "/rgblock clear")));
        ui.sendMessage(player, ChatUi.helpLine("/rgblock trust", lang.raw("block.help-trust"),
                lang.raw("common.hover-suggest", "command", "/rgblock trust")));
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) {
            String prefix = args[0].toLowerCase(Locale.ROOT);
            List<String> out = new ArrayList<>();
            for (String s : List.of("on", "off", "toggle", "list", "show", "clear", "trust", "help")) {
                if (s.startsWith(prefix)) {
                    out.add(s);
                }
            }
            return out;
        }
        if (args.length == 2 && "trust".equalsIgnoreCase(args[0])) {
            String prefix = args[1].toLowerCase(Locale.ROOT);
            List<String> out = new ArrayList<>();
            for (String s : List.of("add", "remove", "list", "cancel")) {
                if (s.startsWith(prefix)) {
                    out.add(s);
                }
            }
            return out;
        }
        if (args.length == 3 && "trust".equalsIgnoreCase(args[0])
                && ("add".equalsIgnoreCase(args[1]) || "remove".equalsIgnoreCase(args[1]))) {
            String prefix = args[2].toLowerCase(Locale.ROOT);
            List<String> out = new ArrayList<>();
            for (Player online : Bukkit.getOnlinePlayers()) {
                if (online.getName().toLowerCase(Locale.ROOT).startsWith(prefix)) {
                    if (!(sender instanceof Player p) || p.canSee(online)) {
                        out.add(online.getName());
                    }
                }
            }
            return out;
        }
        return Collections.emptyList();
    }

    // ==================== 54-Slot GUIs ====================

    void openRegionListGui(Player player, World world, String regionId, int requestedPage) {
        List<BlockRule> rules = getActiveRulesInRegion(world, regionId);
        int perPage = LIST_INNER_SLOTS.length;
        int maxPage = Math.max(0, (rules.size() - 1) / perPage);
        int page = Math.max(0, Math.min(requestedPage, maxPage));
        int limit = getPlayerBlockLimit(player);
        int unlimitedSentinel = plugin.getPluginConfig().getUnlimitedValue();
        String limitText = limit >= unlimitedSentinel ? String.valueOf(rules.size()) : (rules.size() + " / " + limit);

        LangManager lang = plugin.getLangManager();
        PlatformUi ui = plugin.getPlatformUi();
        PluginConfig cfg = plugin.getPluginConfig();
        int hlSec = cfg.getHighlightDurationSeconds();
        String lmb = lang.raw("common.left-click");
        String rmb = lang.raw("common.right-click");
        String shiftLmb = lang.raw("common.shift-left-click");
        String shiftRmb = lang.raw("common.shift-right-click");

        RegionBlockListHolder holder = new RegionBlockListHolder(world.getName().toLowerCase(Locale.ROOT), regionId, page, rules);
        Inventory inv = ui.createInventory(holder, 54,
                ChatUi.guiTitle(lang.raw("block.gui.list.title", "region", regionId)));
        ui.fillBordered54(inv, Material.ORANGE_STAINED_GLASS_PANE, Material.GRAY_STAINED_GLASS_PANE);

        boolean editingNow = isInEditMode(player.getUniqueId());
        List<UiText> headerLore = new ArrayList<>();
        headerLore.add(ChatUi.loreRail(lang.raw("block.gui.list.region-label"), regionId, ChatUi.WHITE));
        headerLore.add(ChatUi.loreRail(lang.raw("block.gui.list.marked-label"), limitText, ChatUi.MINT));
        headerLore.add(ChatUi.loreRail(
                lang.raw("block.gui.list.edit-label"),
                lang.raw(editingNow ? "block.gui.list.edit-on" : "block.gui.list.edit-off"),
                editingNow ? ChatUi.MINT : ChatUi.MUTED
        ));
        headerLore.add(ChatUi.empty());
        for (String line : lang.rawList("block.gui.list.header-hint")) {
            headerLore.add(ChatUi.text(line, ChatUi.SAND));
        }

        inv.setItem(4, ui.createButton(
                Material.TRIPWIRE_HOOK,
                ChatUi.text(lang.raw("block.gui.list.header-title", "region", regionId), ChatUi.GOLD),
                headerLore,
                editingNow
        ));

        int start = page * perPage;
        for (int idx = 0; idx < perPage; idx++) {
            int dataIndex = start + idx;
            if (dataIndex >= rules.size()) {
                break;
            }
            BlockRule r = rules.get(dataIndex);
            Material mat = VersionCompat.matchMaterialSafe(r.materialName(), Material.OAK_DOOR);
            String mColor = modeColor(r.mode());
            List<UiText> lore = new ArrayList<>();
            lore.add(ChatUi.loreRail(lang.raw("block.gui.list.coords-label"), r.coord().coordsLabel(), ChatUi.WHITE));
            lore.add(ChatUi.loreRail(lang.raw("block.gui.list.mode-label"), modeTitle(r.mode()), mColor));
            if (r.mode() == AccessMode.WHITELIST) {
                lore.add(ChatUi.loreRail(lang.raw("block.gui.list.trusted-label"), String.valueOf(r.trustedPlayers().size()), ChatUi.PURPLE));
            }
            lore.add(ChatUi.text(modeHint(r.mode()), ChatUi.MUTED));
            lore.add(ChatUi.empty());
            lore.add(ChatUi.loreAction(lmb, lang.raw("block.gui.list.action-edit")));
            lore.add(ChatUi.loreSecondaryAction(rmb, lang.raw("block.gui.list.action-highlight", "seconds", String.valueOf(hlSec))));
            lore.add(ChatUi.loreDangerAction(shiftRmb, lang.raw("block.gui.list.action-remove")));

            inv.setItem(LIST_INNER_SLOTS[idx], ui.createButton(
                    mat,
                    ChatUi.translatableBlock(mat, mColor),
                    lore,
                    false
            ));
        }

        if (rules.isEmpty()) {
            List<UiText> emptyLore = new ArrayList<>();
            for (String line : lang.rawList("block.gui.list.empty-lore")) {
                emptyLore.add(ChatUi.text(line, ChatUi.SAND));
            }
            inv.setItem(22, ui.createButton(
                    Material.LIGHT_GRAY_STAINED_GLASS_PANE,
                    ChatUi.text(lang.raw("block.gui.list.empty-title"), ChatUi.MUTED),
                    emptyLore,
                    false
            ));
        }

        if (!cfg.getBlockGuiBackCommand().isBlank()) {
            inv.setItem(45, ui.createButton(
                    Material.ARROW,
                    ChatUi.text(lang.raw("common.back"), ChatUi.GOLD),
                    List.of(ChatUi.loreAction(lmb, lang.raw("common.back"))),
                    false
            ));
        }
        if (page > 0) {
            inv.setItem(46, ui.createButton(
                    Material.ARROW,
                    ChatUi.text(lang.raw("common.previous-page", "page", String.valueOf(page)), ChatUi.GOLD),
                    List.of(ChatUi.loreAction(lmb, lang.raw("common.previous-page", "page", String.valueOf(page)))),
                    false
            ));
        }
        inv.setItem(47, ui.createButton(
                editingNow ? Material.LIME_DYE : Material.ENDER_EYE,
                ChatUi.text(lang.raw(editingNow ? "block.gui.list.toggle-on-title" : "block.gui.list.toggle-off-title"),
                        editingNow ? ChatUi.MINT : ChatUi.GOLD),
                List.of(
                        ChatUi.loreRail(
                                lang.raw("block.gui.list.status-label"),
                                lang.raw(editingNow ? "block.gui.list.edit-on" : "block.gui.list.edit-off"),
                                editingNow ? ChatUi.MINT : ChatUi.MUTED
                        ),
                        ChatUi.empty(),
                        ChatUi.loreAction(lmb, lang.raw(editingNow ? "block.gui.list.action-toggle-off" : "block.gui.list.action-toggle-on"))
                ),
                editingNow
        ));
        inv.setItem(49, ui.createButton(
                Material.BARRIER,
                ChatUi.text(lang.raw("common.close"), ChatUi.CORAL),
                List.of(ChatUi.loreAction(lmb, lang.raw("common.close"))),
                false
        ));
        inv.setItem(51, ui.createButton(
                Material.SPECTRAL_ARROW,
                ChatUi.text(lang.raw("block.gui.list.highlight-all-title", "seconds", String.valueOf(hlSec)), ChatUi.CYAN),
                List.of(ChatUi.loreAction(lmb, lang.raw("block.gui.list.highlight-all-desc"))),
                false
        ));
        if (page < maxPage) {
            inv.setItem(52, ui.createButton(
                    Material.ARROW,
                    ChatUi.text(lang.raw("common.next-page", "page", String.valueOf(page + 2)), ChatUi.GOLD),
                    List.of(ChatUi.loreAction(lmb, lang.raw("common.next-page", "page", String.valueOf(page + 2)))),
                    false
            ));
        }
        inv.setItem(53, ui.createButton(
                Material.TNT,
                ChatUi.text(lang.raw("block.gui.list.clear-all-title"), ChatUi.CORAL),
                List.of(
                        ChatUi.loreRail(lang.raw("block.gui.list.clear-all-count"), String.valueOf(rules.size()), ChatUi.CORAL),
                        ChatUi.empty(),
                        ChatUi.loreDangerAction(shiftLmb, lang.raw("block.gui.list.clear-all-desc"))
                ),
                false
        ));

        player.openInventory(inv);
    }

    void openBlockEditGui(Player player, Block rawBlock, String regionId) {
        Block canon = canonicalize(rawBlock);
        Block effective = canon != null ? canon : rawBlock;
        BlockRule current = lookupValidRule(effective);
        AccessMode activeMode = current != null ? current.mode() : null;
        Material mat = effective.getType();
        BlockCoord coord = BukkitBlockCanonicalizer.toCoord(effective);
        int trustedCount = current != null ? current.trustedPlayers().size() : 0;

        LangManager lang = plugin.getLangManager();
        PlatformUi ui = plugin.getPlatformUi();
        String lmb = lang.raw("common.left-click");

        BlockRuleEditHolder holder = new BlockRuleEditHolder(coord, regionId, mat);
        UiText title = ChatUi.guiTitle(
                ChatUi.text(lang.raw("block.gui.edit.title") + " · ", ChatUi.GUI_TITLE)
                        .append(ChatUi.translatableBlock(mat, ChatUi.GOLD))
        );
        Inventory inv = ui.createInventory(holder, 54, title);
        ui.fillBordered54(inv, Material.ORANGE_STAINED_GLASS_PANE, Material.GRAY_STAINED_GLASS_PANE);

        inv.setItem(4, ui.createButton(
                VersionCompat.matchMaterialSafe(mat.name(), Material.CHEST),
                ChatUi.translatableBlock(mat, ChatUi.GOLD),
                List.of(
                        ChatUi.loreRail(lang.raw("block.gui.list.region-label"), regionId, ChatUi.WHITE),
                        ChatUi.loreRail(lang.raw("block.gui.list.coords-label"), coord.coordsLabel(), ChatUi.WHITE),
                        ChatUi.loreRail(
                                lang.raw("block.gui.list.mode-label"),
                                activeMode == null ? lang.raw("block.modes.default.title") : modeTitle(activeMode),
                                activeMode == null ? ChatUi.MUTED : modeColor(activeMode)
                        )
                ),
                false
        ));

        inv.setItem(19, buildModeButton(Material.LIME_DYE, AccessMode.ALLOW_ALL, activeMode == AccessMode.ALLOW_ALL));
        inv.setItem(21, buildModeButton(Material.RED_DYE, AccessMode.DENY_GUESTS, activeMode == AccessMode.DENY_GUESTS));
        inv.setItem(23, buildModeButton(Material.GOLD_INGOT, AccessMode.OWNER_ONLY, activeMode == AccessMode.OWNER_ONLY));
        inv.setItem(25, buildModeButton(Material.AMETHYST_SHARD, AccessMode.WHITELIST, activeMode == AccessMode.WHITELIST));

        inv.setItem(30, ui.createButton(
                Material.PLAYER_HEAD,
                ChatUi.text(lang.raw("block.gui.edit.whitelist-btn-title"), ChatUi.PURPLE),
                List.of(
                        ChatUi.loreRail(
                                lang.raw("block.gui.edit.whitelist-btn-count"),
                                trustedCount + " / " + plugin.getPluginConfig().getMaxWhitelistPerBlock(),
                                ChatUi.PURPLE
                        ),
                        ChatUi.empty(),
                        ChatUi.loreAction(lmb, lang.raw("block.gui.edit.whitelist-btn-desc"))
                ),
                activeMode == AccessMode.WHITELIST
        ));

        List<UiText> resetLore = new ArrayList<>();
        for (String line : lang.rawList("block.modes.default.lore")) {
            resetLore.add(ChatUi.text(line, ChatUi.SAND));
        }
        resetLore.add(ChatUi.empty());
        resetLore.add(ChatUi.loreAction(lmb, lang.raw("block.gui.edit.reset-action")));

        inv.setItem(32, ui.createButton(
                Material.GRAY_DYE,
                ChatUi.text(lang.raw("block.modes.default.title"), ChatUi.MUTED),
                resetLore,
                activeMode == null
        ));

        inv.setItem(45, ui.createButton(
                Material.ARROW,
                ChatUi.text(lang.raw("common.back"), ChatUi.GOLD),
                List.of(ChatUi.loreAction(lmb, lang.raw("block.gui.edit.back-to-list"))),
                false
        ));
        inv.setItem(49, ui.createButton(
                Material.BARRIER,
                ChatUi.text(lang.raw("common.close"), ChatUi.CORAL),
                List.of(ChatUi.loreAction(lmb, lang.raw("common.close"))),
                false
        ));

        player.openInventory(inv);
    }

    private org.bukkit.inventory.ItemStack buildModeButton(Material icon, AccessMode mode, boolean active) {
        LangManager lang = plugin.getLangManager();
        String title = modeTitle(mode);
        List<UiText> lore = new ArrayList<>();
        List<String> lines = lang.rawList("block.modes." + mode.langKey() + ".lore");
        for (int i = 0; i < lines.size(); i++) {
            String color = (i == lines.size() - 1 && mode == AccessMode.ALLOW_ALL) ? ChatUi.CORAL : ChatUi.SAND;
            lore.add(ChatUi.text(lines.get(i), color));
        }
        lore.add(ChatUi.empty());
        lore.add(ChatUi.loreAction(
                lang.raw("common.left-click"),
                lang.raw("block.gui.edit.select-mode", "mode", title)
        ));
        return plugin.getPlatformUi().createButton(icon, ChatUi.text(title, modeColor(mode)), lore, active);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) {
            return;
        }
        InventoryHolder holder = event.getInventory().getHolder();
        if (holder instanceof RegionBlockListHolder listHolder) {
            event.setCancelled(true);
            handleListGuiClick(player, listHolder, event);
        } else if (holder instanceof BlockRuleEditHolder editHolder) {
            event.setCancelled(true);
            handleEditGuiClick(player, editHolder, event.getRawSlot());
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onInventoryDrag(InventoryDragEvent event) {
        InventoryHolder holder = event.getInventory().getHolder();
        if (holder instanceof RegionBlockListHolder || holder instanceof BlockRuleEditHolder) {
            event.setCancelled(true);
        }
    }

    private void handleListGuiClick(Player player, RegionBlockListHolder holder, InventoryClickEvent event) {
        int slot = event.getRawSlot();
        if (slot < 0 || slot >= 54) {
            return;
        }
        FoliaScheduler scheduler = plugin.getScheduler();
        LangManager lang = plugin.getLangManager();
        PlatformUi ui = plugin.getPlatformUi();
        PluginConfig cfg = plugin.getPluginConfig();

        if (slot == 49) {
            scheduler.runForPlayer(player, player::closeInventory);
            return;
        }
        if (slot == 45 && !cfg.getBlockGuiBackCommand().isBlank()) {
            String cmd = stripLeadingSlash(cfg.getBlockGuiBackCommand());
            scheduler.runForPlayer(player, () -> {
                player.closeInventory();
                player.performCommand(cmd);
            });
            return;
        }

        World world = Bukkit.getWorld(holder.worldName());
        if (world == null || !canUseRgblockInContext(player, true) || !canManageRegion(player, world, holder.regionId())) {
            if (world != null && !canManageRegion(player, world, holder.regionId())) {
                ui.sendMessage(player, ChatUi.text(lang.raw("block.owner-lost", "region", holder.regionId()), ChatUi.CORAL));
            }
            scheduler.runForPlayer(player, player::closeInventory);
            return;
        }

        if (slot == 46 && holder.page() > 0) {
            scheduler.runForPlayer(player, () -> openRegionListGui(player, world, holder.regionId(), holder.page() - 1));
            return;
        }
        if (slot == 47) {
            boolean wasEditing = isInEditMode(player.getUniqueId());
            if (wasEditing) {
                editModeExpiresMs.remove(player.getUniqueId());
            } else {
                refreshEditSession(player);
            }
            scheduler.runForPlayer(player, () -> {
                player.closeInventory();
                if (wasEditing) {
                    disableEditMode(player);
                } else {
                    enableEditMode(player);
                }
            });
            return;
        }
        if (slot == 51) {
            int seconds = cfg.getHighlightDurationSeconds();
            highlightUntilMs.put(player.getUniqueId(), System.currentTimeMillis() + seconds * 1000L);
            focusedHighlightCoord.remove(player.getUniqueId());
            scheduler.runForPlayer(player, () -> {
                player.closeInventory();
                ui.sendMessage(player, ChatUi.text(lang.raw(
                        "block.show-region-enabled",
                        "region", holder.regionId(),
                        "seconds", String.valueOf(seconds)
                ), ChatUi.MINT));
            });
            return;
        }
        if (slot == 52) {
            int maxPage = Math.max(0, (holder.rules().size() - 1) / LIST_INNER_SLOTS.length);
            if (holder.page() < maxPage) {
                scheduler.runForPlayer(player, () -> openRegionListGui(player, world, holder.regionId(), holder.page() + 1));
            }
            return;
        }
        if (slot == 53) {
            if (!event.isShiftClick()) {
                ui.sendMessage(player, ChatUi.text(lang.raw("block.clear-shift-hint"), ChatUi.GOLD));
                return;
            }
            List<BlockRule> liveRules = getActiveRulesInRegion(world, holder.regionId());
            if (liveRules.isEmpty()) {
                return;
            }
            if (!fireChangeEvent(BlockRuleChangeEvent.ChangeAction.CLEAR_REGION,
                    world.getName().toLowerCase(Locale.ROOT), holder.regionId(), null, null, null, player)) {
                return;
            }
            for (BlockRule r : liveRules) {
                removeRuleInternal(r.coord());
            }
            scheduler.runForPlayer(player, () -> {
                openRegionListGui(player, world, holder.regionId(), 0);
                ui.sendMessage(player, ChatUi.text(lang.raw(
                        "block.clear-done",
                        "count", String.valueOf(liveRules.size()),
                        "region", holder.regionId()
                ), ChatUi.MINT));
            });
            return;
        }

        int indexInPage = -1;
        for (int i = 0; i < LIST_INNER_SLOTS.length; i++) {
            if (LIST_INNER_SLOTS[i] == slot) {
                indexInPage = i;
                break;
            }
        }
        if (indexInPage < 0) {
            return;
        }
        int ruleIdx = holder.page() * LIST_INNER_SLOTS.length + indexInPage;
        if (ruleIdx >= holder.rules().size()) {
            return;
        }
        BlockRule snapshotRule = holder.rules().get(ruleIdx);
        BlockRule rule = rulesByCoord.get(snapshotRule.coord());
        if (rule == null || !rule.regionId().equalsIgnoreCase(holder.regionId())) {
            scheduler.runForPlayer(player, () -> openRegionListGui(player, world, holder.regionId(), holder.page()));
            return;
        }
        Block block = world.getBlockAt(rule.x(), rule.y(), rule.z());

        if (event.isRightClick() && event.isShiftClick()) {
            if (!fireChangeEvent(BlockRuleChangeEvent.ChangeAction.REMOVE,
                    rule.world(), rule.regionId(), rule.coord(), rule, null, player)) {
                return;
            }
            removeRuleInternal(rule.coord());
            scheduler.runForPlayer(player, () -> {
                openRegionListGui(player, world, holder.regionId(), holder.page());
                ui.sendMessage(player, ChatUi.text(lang.raw("block.rule-removed", "coords", rule.coord().coordsLabel()), ChatUi.GOLD));
            });
            return;
        }
        if (event.isRightClick()) {
            int seconds = cfg.getHighlightDurationSeconds();
            focusedHighlightCoord.put(player.getUniqueId(), rule.coord());
            highlightUntilMs.put(player.getUniqueId(), System.currentTimeMillis() + seconds * 1000L);
            scheduler.runForPlayer(player, () -> {
                player.closeInventory();
                ui.sendMessage(player, ChatUi.text(lang.raw(
                        "block.show-focused-enabled",
                        "coords", rule.coord().coordsLabel(),
                        "seconds", String.valueOf(seconds)
                ), ChatUi.GOLD));
            });
            return;
        }

        scheduler.runForPlayer(player, () -> openBlockEditGui(player, block, holder.regionId()));
    }

    private void handleEditGuiClick(Player player, BlockRuleEditHolder holder, int slot) {
        if (slot < 0 || slot >= 54) {
            return;
        }
        FoliaScheduler scheduler = plugin.getScheduler();
        LangManager lang = plugin.getLangManager();
        PlatformUi ui = plugin.getPlatformUi();

        if (slot == 49) {
            scheduler.runForPlayer(player, player::closeInventory);
            return;
        }
        World world = Bukkit.getWorld(holder.coord().world());
        if (world == null || !canUseRgblockInContext(player, true) || !canManageRegion(player, world, holder.regionId())) {
            if (world != null && !canManageRegion(player, world, holder.regionId())) {
                ui.sendMessage(player, ChatUi.text(lang.raw("block.owner-lost", "region", holder.regionId()), ChatUi.CORAL));
            }
            scheduler.runForPlayer(player, player::closeInventory);
            return;
        }
        if (slot == 45) {
            scheduler.runForPlayer(player, () -> openRegionListGui(player, world, holder.regionId(), 0));
            return;
        }
        if (slot == 30) {
            scheduler.runForPlayer(player, () -> whitelistGuiManager.openWhitelistGui(player, holder.coord(), holder.regionId(), 0));
            return;
        }
        if (slot != 19 && slot != 21 && slot != 23 && slot != 25 && slot != 32) {
            return;
        }

        AccessMode target = switch (slot) {
            case 19 -> AccessMode.ALLOW_ALL;
            case 21 -> AccessMode.DENY_GUESTS;
            case 23 -> AccessMode.OWNER_ONLY;
            case 25 -> AccessMode.WHITELIST;
            default -> null;
        };

        Block block = world.getBlockAt(holder.coord().x(), holder.coord().y(), holder.coord().z());
        scheduler.runForPlayer(player, () -> {
            if (!canUseRgblockInContext(player, false) || !canManageRegion(player, world, holder.regionId())) {
                player.closeInventory();
                return;
            }
            Block canon = canonicalize(block);
            if (target != null && (canon == null
                    || !isConfigurableBlock(canon)
                    || !isInsideRegion(world, holder.regionId(), canon))) {
                ui.sendMessage(player, ChatUi.text(lang.raw("block.block-no-longer-configurable"), ChatUi.CORAL));
                openRegionListGui(player, world, holder.regionId(), 0);
                return;
            }
            Block applyTarget = canon != null ? canon : block;
            applyBlockRule(player, applyTarget, holder.regionId(), target, true);
            openBlockEditGui(player, applyTarget, holder.regionId());
        });
    }

    // ==================== Helpers ====================

    private String modeTitle(AccessMode mode) {
        return plugin.getLangManager().raw("block.modes." + mode.langKey() + ".title");
    }

    private String modeHint(AccessMode mode) {
        return plugin.getLangManager().raw("block.modes." + mode.langKey() + ".hint");
    }

    private static String modeColor(AccessMode mode) {
        return switch (mode) {
            case ALLOW_ALL -> ChatUi.MINT;
            case DENY_GUESTS -> ChatUi.CORAL;
            case OWNER_ONLY -> ChatUi.GOLD;
            case WHITELIST -> ChatUi.PURPLE;
        };
    }

    private static int[] modeParticleRgb(AccessMode mode) {
        return switch (mode) {
            case ALLOW_ALL -> new int[]{0x6E, 0xE7, 0xB7};
            case DENY_GUESTS -> new int[]{0xFF, 0x80, 0x80};
            case OWNER_ONLY -> new int[]{0xFF, 0xE0, 0x82};
            case WHITELIST -> new int[]{0xC4, 0xB5, 0xFD};
        };
    }

    private static String stripLeadingSlash(String command) {
        String trimmed = command.trim();
        return trimmed.startsWith("/") ? trimmed.substring(1) : trimmed;
    }

    private static InventoryHolder getHolderSafe(Inventory inv) {
        if (inv == null) {
            return null;
        }
        if (INV_GET_HOLDER_NO_SNAPSHOT != null) {
            try {
                Object holder = INV_GET_HOLDER_NO_SNAPSHOT.invoke(inv, Boolean.FALSE);
                return (holder instanceof InventoryHolder ih) ? ih : null;
            } catch (Throwable ignored) {
                // Fall back to standard Spigot getHolder()
            }
        }
        return inv.getHolder();
    }

    private static InventoryHolder getDoubleChestSideSafe(DoubleChest dc, boolean left) {
        if (dc == null) {
            return null;
        }
        Method m = left ? DC_LEFT_NO_SNAPSHOT : DC_RIGHT_NO_SNAPSHOT;
        if (m != null) {
            try {
                Object side = m.invoke(dc, Boolean.FALSE);
                return (side instanceof InventoryHolder ih) ? ih : null;
            } catch (Throwable ignored) {
                // Fall back to standard Spigot side accessor
            }
        }
        return left ? dc.getLeftSide() : dc.getRightSide();
    }

    private static Method findMethod(Class<?> owner, String name, Class<?>... params) {
        try {
            return owner.getMethod(name, params);
        } catch (NoSuchMethodException ignored) {
            return null;
        }
    }

    private record RegionBlockListHolder(String worldName, String regionId, int page, List<BlockRule> rules)
            implements InventoryHolder {
        @Override
        public Inventory getInventory() {
            return null;
        }
    }

    private record BlockRuleEditHolder(BlockCoord coord, String regionId, Material material)
            implements InventoryHolder {
        @Override
        public Inventory getInventory() {
            return null;
        }
    }
}
