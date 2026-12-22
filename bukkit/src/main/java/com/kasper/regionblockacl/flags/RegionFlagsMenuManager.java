package com.kasper.regionblockacl.flags;

import com.kasper.regionblockacl.RegionBlockAclPlugin;
import com.kasper.regionblockacl.common.util.MinecraftTimeFormatter;
import com.kasper.regionblockacl.config.LangManager;
import com.kasper.regionblockacl.config.PluginConfig;
import com.kasper.regionblockacl.flags.FlagsGuiConfig.FlagEntry;
import com.kasper.regionblockacl.flags.FlagsGuiConfig.FlagKind;
import com.kasper.regionblockacl.flags.FlagsGuiConfig.TimePreset;
import com.kasper.regionblockacl.integration.VaultEconomyHook;
import com.kasper.regionblockacl.platform.ChatUi;
import com.kasper.regionblockacl.platform.PlatformUi;
import com.kasper.regionblockacl.platform.UiText;
import com.kasper.regionblockacl.platform.VersionCompat;
import com.kasper.regionblockacl.platform.WorldGuardCompat;
import com.sk89q.worldedit.math.BlockVector3;
import com.sk89q.worldedit.world.weather.WeatherType;
import com.sk89q.worldedit.world.weather.WeatherTypes;
import com.sk89q.worldguard.LocalPlayer;
import com.sk89q.worldguard.protection.ApplicableRegionSet;
import com.sk89q.worldguard.protection.flags.Flag;
import com.sk89q.worldguard.protection.flags.FlagContext;
import com.sk89q.worldguard.protection.flags.InvalidFlagFormat;
import com.sk89q.worldguard.protection.flags.RegistryFlag;
import com.sk89q.worldguard.protection.flags.StateFlag;
import com.sk89q.worldguard.protection.flags.StringFlag;
import com.sk89q.worldguard.protection.managers.RegionManager;
import com.sk89q.worldguard.protection.regions.ProtectedRegion;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;

/**
 * Configurable 54-slot Visual WorldGuard Flags GUI ({@code /rgflags}), driven by
 * {@code flags-gui.yml} with optional Vault economy integration, dynamic WorldGuard flag
 * resolution across MC 1.20.4–26.4.1, Folia-safe scheduling, and safe chat input for text/title flags.
 */
public final class RegionFlagsMenuManager implements Listener {

    private static final int[] INNER_SLOTS = {
            10, 11, 12, 13, 14, 15, 16,
            19, 20, 21, 22, 23, 24, 25,
            28, 29, 30, 31, 32, 33, 34,
            37, 38, 39, 40, 41, 42, 43
    };

    private static final int PREV_PAGE_SLOT = 47;
    private static final int NEXT_PAGE_SLOT = 51;

    private static final Pattern OBFUSCATION_PATTERN = Pattern.compile("(?i)[&§]k");
    private static final Pattern LEGACY_CODE_PATTERN = Pattern.compile("(?i)[&§][0-9a-fk-orx]");

    private static final Map<String, String> FLAG_NAME_ALIASES = Map.of(
            "place-vehicle", "vehicle-place",
            "ender-build", "enderman-grief",
            "greet-message", "greeting",
            "farewell-message", "farewell",
            "greet-title", "greeting-title",
            "mushrooms", "mushroom-growth",
            "mushroom-growth", "mushrooms",
            "trample-blocks", "block-trampling",
            "block-trampling", "trample-blocks"
    );

    private static final String SOUND_CLICK = "minecraft:ui.button.click";
    private static final String SOUND_DENY = "minecraft:entity.villager.no";
    private static final String SOUND_LOCKED = "minecraft:block.note_block.bass";
    private static final String SOUND_CONFIRM = "minecraft:block.note_block.pling";
    private static final String SOUND_PROMPT = "minecraft:block.note_block.chime";
    private static final String SOUND_SUCCESS = "minecraft:entity.experience_orb.pickup";
    private static final String SOUND_RESET_SINGLE = "minecraft:block.sniffer_egg.plop";
    private static final String SOUND_RESET_ALL = "minecraft:item.brush.brushing.generic";

    private record ResolvedFlag(FlagEntry entry, Flag<?> flag) {
    }

    private record ResolvedLayout(
            List<ResolvedFlag> flags,
            Map<Integer, Map<Integer, ResolvedFlag>> byPageAndSlot,
            int pageCount
    ) {
        Map<Integer, ResolvedFlag> pageSlots(int page) {
            return byPageAndSlot.getOrDefault(page, Map.of());
        }

        ResolvedFlag flagAt(int page, int slot) {
            return pageSlots(page).get(slot);
        }
    }

    private record OwnedRegionRef(String worldName, String regionId, ProtectedRegion region) {
    }

    private record PendingFlagInput(String worldName, String regionId, ResolvedFlag resolved, int returnPage) {
    }

    private record ClearConfirm(String regionKey, long expiresAtMs) {
    }

    private final RegionBlockAclPlugin plugin;
    private final FlagsGuiConfig flagsConfig;
    private final VaultEconomyHook economyHook;

    private final Map<UUID, PendingFlagInput> pendingInputs = new ConcurrentHashMap<>();
    private final Map<UUID, ClearConfirm> clearConfirms = new ConcurrentHashMap<>();
    private final Set<UUID> openMenuViewers = ConcurrentHashMap.newKeySet();

    private volatile ResolvedLayout cachedLayout;

    public RegionFlagsMenuManager(
            RegionBlockAclPlugin plugin,
            FlagsGuiConfig flagsConfig,
            VaultEconomyHook economyHook
    ) {
        this.plugin = plugin;
        this.flagsConfig = flagsConfig;
        this.economyHook = economyHook;
    }

    public void reload() {
        flagsConfig.reload();
        if (economyHook != null) {
            economyHook.init();
        }
        this.cachedLayout = resolveLayout();
    }

    public void shutdown() {
        for (UUID uuid : new ArrayList<>(openMenuViewers)) {
            Player player = Bukkit.getPlayer(uuid);
            if (player != null && player.isOnline()) {
                try {
                    player.closeInventory();
                } catch (Throwable ignored) {
                }
            }
        }
        openMenuViewers.clear();
        for (UUID uuid : new ArrayList<>(pendingInputs.keySet())) {
            if (pendingInputs.remove(uuid) != null) {
                plugin.getChatInputService().cancelInput(uuid);
            }
        }
        clearConfirms.clear();
        this.cachedLayout = null;
    }

    public boolean hasPendingInput(Player player) {
        if (player == null) {
            return false;
        }
        UUID uuid = player.getUniqueId();
        if (!pendingInputs.containsKey(uuid)) {
            return false;
        }
        if (!plugin.getChatInputService().hasPendingInput(uuid)) {
            pendingInputs.remove(uuid);
            return false;
        }
        return true;
    }

    public void cancelPendingInput(Player player, boolean reopenEditor) {
        if (player == null) {
            return;
        }
        UUID uuid = player.getUniqueId();
        PendingFlagInput pending = pendingInputs.remove(uuid);
        if (pending == null) {
            sendText(player, lang().raw("flags.no-active-input"), ChatUi.SAND);
            return;
        }
        plugin.getChatInputService().cancelInput(uuid);
        VersionCompat.playSound(player, SOUND_CLICK, 0.7f, 0.9f);
        sendText(player, lang().raw("flags.input.cancelled",
                "flag", resolveFlagDisplayName(pending.resolved().entry())), ChatUi.MUTED);
        if (reopenEditor && canOpenInContext(player, false)) {
            openEditorForRef(player, pending.worldName(), pending.regionId(), pending.returnPage());
        }
    }

    public List<String> getOwnedRegionNames(Player player) {
        if (player == null || !WorldGuardCompat.isAvailable()) {
            return List.of();
        }
        List<OwnedRegionRef> refs = collectPlayerOwnedRegions(player, false);
        List<String> names = new ArrayList<>(refs.size());
        for (OwnedRegionRef ref : refs) {
            if (!names.contains(ref.regionId())) {
                names.add(ref.regionId());
            }
        }
        return names;
    }

    public void openMenu(Player player, String explicitRegionArg) {
        if (player == null) {
            return;
        }
        if (!plugin.getPluginConfig().isFlagsGuiEnabled()) {
            sendText(player, lang().raw("flags.disabled"), ChatUi.CORAL);
            return;
        }
        if (!WorldGuardCompat.isAvailable()) {
            sendText(player, lang().raw("common.worldguard-unavailable"), ChatUi.CORAL);
            return;
        }
        if (!canOpenInContext(player, true)) {
            return;
        }

        if (explicitRegionArg != null && !explicitRegionArg.isBlank()) {
            String query = explicitRegionArg.trim();
            if (isCancelWord(query) && (hasPendingInput(player) || findEditableById(player, query) == null)) {
                cancelPendingInput(player, true);
                return;
            }
            resolveAndOpenExplicit(player, query);
            return;
        }

        OwnedRegionRef atFeet = findHighestEditableAt(player, player.getLocation());
        if (atFeet != null) {
            openEditorInventory(player, atFeet.worldName(), atFeet.regionId());
            return;
        }

        List<OwnedRegionRef> owned = collectPlayerOwnedRegions(player, true);
        if (owned.isEmpty()) {
            VersionCompat.playSound(player, SOUND_DENY, 0.8f, 1.0f);
            PlatformUi ui = plugin.getPlatformUi();
            ui.sendMessage(player, ChatUi.header(
                    lang().raw("flags.no-regions-title"),
                    lang().raw("flags.no-regions-subtitle")
            ));
            ui.sendMessage(player, ChatUi.railText(lang().raw("flags.no-regions-body"), ChatUi.SAND));
            return;
        }
        if (owned.size() == 1) {
            OwnedRegionRef only = owned.get(0);
            openEditorInventory(player, only.worldName(), only.regionId());
            return;
        }
        openSelectorInventory(player, owned, 0);
    }

    // ─────────────────────────────────────────────────────────────────────
    // GUI Construction: 54-Slot Flag Editor & Owned Regions Selector
    // ─────────────────────────────────────────────────────────────────────

    private void resolveAndOpenExplicit(Player player, String regionId) {
        OwnedRegionRef editable = findEditableById(player, regionId);
        if (editable != null) {
            openEditorInventory(player, editable.worldName(), editable.regionId());
            return;
        }
        for (World world : orderedAllowedWorlds(player)) {
            RegionManager rm = WorldGuardCompat.getRegionManager(world);
            if (rm == null) {
                continue;
            }
            ProtectedRegion region = WorldGuardCompat.findRegionCaseInsensitive(rm, regionId);
            if (region != null && !isBlockedRegion(region)) {
                VersionCompat.playSound(player, SOUND_DENY, 0.8f, 1.0f);
                sendText(player, lang().raw("flags.not-owner", "region", region.getId()), ChatUi.CORAL);
                return;
            }
        }
        VersionCompat.playSound(player, SOUND_DENY, 0.8f, 1.0f);
        sendText(player, lang().raw("flags.region-not-found", "region", regionId), ChatUi.CORAL);
    }

    private void openEditorForRef(Player player, String worldName, String regionId) {
        openEditorForRef(player, worldName, regionId, 0);
    }

    private void openEditorForRef(Player player, String worldName, String regionId, int requestedPage) {
        if (!canOpenInContext(player, true)) {
            return;
        }
        World world = Bukkit.getWorld(worldName);
        RegionManager rm = WorldGuardCompat.getRegionManager(world);
        ProtectedRegion region = rm != null ? WorldGuardCompat.findRegionCaseInsensitive(rm, regionId) : null;
        if (world == null || region == null || isBlockedRegion(region) || !canEditRegion(player, region)) {
            VersionCompat.playSound(player, SOUND_DENY, 0.8f, 1.0f);
            sendText(player, lang().raw("flags.region-unavailable", "region", regionId), ChatUi.CORAL);
            return;
        }
        openEditorInventory(player, world.getName(), region.getId(), requestedPage);
    }

    private void openEditorInventory(Player player, String worldName, String regionId) {
        openEditorInventory(player, worldName, regionId, 0);
    }

    private void openEditorInventory(Player player, String worldName, String regionId, int requestedPage) {
        World world = Bukkit.getWorld(worldName);
        RegionManager rm = WorldGuardCompat.getRegionManager(world);
        ProtectedRegion region = rm != null ? WorldGuardCompat.findRegionCaseInsensitive(rm, regionId) : null;
        if (world == null || region == null || isBlockedRegion(region) || !canEditRegion(player, region)) {
            sendText(player, lang().raw("flags.region-unavailable", "region", regionId), ChatUi.CORAL);
            return;
        }

        ResolvedLayout layout = getLayout();
        int totalPages = Math.max(1, layout.pageCount());
        int safePage = Math.max(0, Math.min(requestedPage, totalPages - 1));

        EditorHolder holder = new EditorHolder(world.getName(), region.getId(), safePage);
        UiText title = ChatUi.guiTitle(lang().raw("flags.gui.editor-title", "region", region.getId()));
        Inventory inv = plugin.getPlatformUi().createInventory(holder, flagsConfig.getSize(), title);
        holder.setInventory(inv);
        renderEditor(inv, player, world, region, safePage);

        plugin.getScheduler().runForPlayer(player, () -> {
            if (!player.isOnline()) {
                return;
            }
            openMenuViewers.add(player.getUniqueId());
            player.openInventory(inv);
            VersionCompat.playSound(player, SOUND_CLICK, 0.65f, 1.05f);
        });
    }

    private void renderEditor(Inventory inv, Player player, World world, ProtectedRegion region, int page) {
        PlatformUi ui = plugin.getPlatformUi();
        LangManager lm = lang();
        ResolvedLayout layout = getLayout();
        int totalPages = Math.max(1, layout.pageCount());
        int safePage = Math.max(0, Math.min(page, totalPages - 1));

        ui.fillBordered54(inv, flagsConfig.getBorderMaterial(), flagsConfig.getInnerMaterial());

        int unlocked = 0;
        for (ResolvedFlag resolved : layout.flags()) {
            if (hasFlagPermission(player, resolved)) {
                unlocked++;
            }
        }
        for (Map.Entry<Integer, ResolvedFlag> slotEntry : layout.pageSlots(safePage).entrySet()) {
            ResolvedFlag resolved = slotEntry.getValue();
            boolean hasPerm = hasFlagPermission(player, resolved);
            inv.setItem(slotEntry.getKey(), buildFlagItem(player, region, resolved, hasPerm));
        }

        List<OwnedRegionRef> ownList = collectPlayerOwnedRegions(player, false);
        int ownCount = ownList.size();
        long volume = Math.max(0L, region.volume());

        List<UiText> headerLore = new ArrayList<>();
        headerLore.add(ChatUi.loreRail(lm.raw("flags.gui.region-label"), region.getId(), ChatUi.GOLD));
        headerLore.add(ChatUi.loreRail(lm.raw("flags.gui.world-label"), world.getName(), ChatUi.SAND));
        headerLore.add(ChatUi.loreRail(
                lm.raw("flags.gui.available-label"),
                lm.raw("flags.gui.available-value",
                        "unlocked", String.valueOf(unlocked),
                        "total", String.valueOf(layout.flags().size())),
                ChatUi.MINT
        ));
        if (totalPages > 1) {
            headerLore.add(ChatUi.loreRail(
                    lm.raw("flags.gui.page-label"),
                    lm.raw("flags.gui.page-value",
                            "page", String.valueOf(safePage + 1),
                            "total", String.valueOf(totalPages)),
                    ChatUi.CYAN
            ));
        }
        headerLore.add(ChatUi.loreRail(
                lm.raw("flags.gui.volume-label"),
                lm.raw("flags.gui.volume-value", "volume", ui.formatNumber(volume)),
                ChatUi.MUTED
        ));
        headerLore.add(ChatUi.empty());
        headerLore.add(ChatUi.loreAction(lm.raw("common.left-click"), lm.raw("flags.gui.action-region-info")));
        if (ownCount > 1) {
            headerLore.add(ChatUi.loreSecondaryAction(
                    lm.raw("common.right-click"),
                    lm.raw("flags.gui.action-switch-region", "count", String.valueOf(ownCount))
            ));
        }

        inv.setItem(4, ui.createButton(
                Material.SHIELD,
                ChatUi.text(lm.raw("flags.gui.region-header-title", "region", region.getId()), ChatUi.GOLD),
                headerLore,
                false
        ));

        int resetAllSlot = flagsConfig.getResetAllSlot();
        if (resetAllSlot >= 0 && resetAllSlot < inv.getSize()) {
            ClearConfirm confirm = clearConfirms.get(player.getUniqueId());
            String rKey = regionKey(world.getName(), region.getId());
            boolean confirming = confirm != null
                    && confirm.regionKey().equals(rKey)
                    && System.currentTimeMillis() <= confirm.expiresAtMs();

            List<UiText> resetLore = new ArrayList<>();
            for (String line : lm.rawList("flags.gui.reset-all-lore")) {
                resetLore.add(ChatUi.text(line, ChatUi.SAND));
            }
            resetLore.add(ChatUi.empty());
            if (confirming) {
                String secs = String.valueOf(Math.max(1L, plugin.getPluginConfig().getClearConfirmSeconds()));
                for (String line : lm.rawList("flags.gui.reset-all-confirm-lore", "seconds", secs)) {
                    resetLore.add(ChatUi.text(line, ChatUi.CORAL));
                }
            } else {
                resetLore.add(ChatUi.loreAction(lm.raw("common.left-click"), lm.raw("flags.gui.reset-all-action")));
            }

            Material brushIcon = VersionCompat.matchMaterialSafe("BRUSH", Material.TNT);
            inv.setItem(resetAllSlot, ui.createButton(
                    brushIcon,
                    ChatUi.text(
                            lm.raw(confirming ? "flags.gui.reset-all-confirm-title" : "flags.gui.reset-all-title"),
                            confirming ? ChatUi.CORAL : ChatUi.GOLD
                    ),
                    resetLore,
                    confirming
            ));
        }

        if (safePage > 0) {
            inv.setItem(PREV_PAGE_SLOT, ui.createButton(
                    Material.PAPER,
                    ChatUi.text(lm.raw("common.previous-page", "page", String.valueOf(safePage)), ChatUi.CYAN),
                    List.of(ChatUi.loreAction(lm.raw("common.left-click"), lm.raw("flags.gui.prev-flags-desc"))),
                    false
            ));
        }
        if (safePage + 1 < totalPages) {
            inv.setItem(NEXT_PAGE_SLOT, ui.createButton(
                    Material.PAPER,
                    ChatUi.text(lm.raw("common.next-page", "page", String.valueOf(safePage + 2)), ChatUi.CYAN),
                    List.of(ChatUi.loreAction(lm.raw("common.left-click"), lm.raw("flags.gui.next-flags-desc"))),
                    false
            ));
        }

        String backCmd = plugin.getPluginConfig().getFlagsGuiBackCommand();
        if (backCmd != null && !backCmd.isBlank()) {
            inv.setItem(45, ui.createButton(
                    Material.ARROW,
                    ChatUi.text(lm.raw("common.back"), ChatUi.GOLD),
                    List.of(ChatUi.loreAction(lm.raw("common.left-click"), lm.raw("flags.gui.back-desc"))),
                    false
            ));
        } else if (ownCount > 1) {
            inv.setItem(45, ui.createButton(
                    Material.ARROW,
                    ChatUi.text(lm.raw("common.back"), ChatUi.GOLD),
                    List.of(ChatUi.loreAction(lm.raw("common.left-click"), lm.raw("flags.gui.back-to-regions-desc"))),
                    false
            ));
        }

        inv.setItem(49, ui.createButton(
                Material.BARRIER,
                ChatUi.text(lm.raw("common.close"), ChatUi.CORAL),
                List.of(ChatUi.loreAction(lm.raw("common.left-click"), lm.raw("flags.gui.close-desc"))),
                false
        ));
    }

    private ItemStack buildFlagItem(
            Player player,
            ProtectedRegion region,
            ResolvedFlag resolved,
            boolean unlocked
    ) {
        PlatformUi ui = plugin.getPlatformUi();
        LangManager lm = lang();
        FlagEntry entry = resolved.entry();
        Flag<?> flag = resolved.flag();

        String stateText = lm.raw("flags.state.default");
        String stateColor = ChatUi.MUTED;
        boolean glint = false;
        boolean isDefault = false;

        switch (entry.kind()) {
            case STATE -> {
                if (flag instanceof StateFlag sf) {
                    StateFlag.State cur = region.getFlag(sf);
                    if (cur == StateFlag.State.ALLOW) {
                        stateText = lm.raw("flags.state.allow");
                        stateColor = ChatUi.MINT;
                        glint = unlocked;
                    } else if (cur == StateFlag.State.DENY) {
                        stateText = lm.raw("flags.state.deny");
                        stateColor = ChatUi.CORAL;
                        glint = unlocked;
                    } else {
                        isDefault = true;
                        stateText = lm.raw("flags.state.default");
                        stateColor = ChatUi.MUTED;
                    }
                } else {
                    isDefault = true;
                    stateText = lm.raw("flags.state.default");
                    stateColor = ChatUi.MUTED;
                }
            }
            case WEATHER -> {
                RegistryFlag<WeatherType> wf = asWeatherFlag(flag);
                WeatherType cur = wf != null ? region.getFlag(wf) : null;
                if (cur == null) {
                    isDefault = true;
                    stateText = lm.raw("flags.state.default");
                    stateColor = ChatUi.MUTED;
                } else {
                    stateText = weatherLabel(cur);
                    stateColor = ChatUi.CYAN;
                    glint = unlocked;
                }
            }
            case TIME -> {
                String cur = (flag instanceof StringFlag sf) ? region.getFlag(sf) : null;
                if (cur == null || cur.isBlank()) {
                    isDefault = true;
                    stateText = lm.raw("flags.state.default");
                    stateColor = ChatUi.MUTED;
                } else {
                    stateText = timeLabel(cur);
                    stateColor = ChatUi.GOLD;
                    glint = unlocked;
                }
            }
            case TEXT, TITLE -> {
                String cur = (flag instanceof StringFlag sf) ? region.getFlag(sf) : null;
                if (cur == null || cur.isBlank()) {
                    isDefault = true;
                    stateText = lm.raw("flags.state.unset");
                    stateColor = ChatUi.MUTED;
                } else {
                    stateText = formatPreviewValue(cur);
                    stateColor = ChatUi.CYAN;
                    glint = unlocked;
                }
            }
        }

        if (isDefault) {
            for (ProtectedRegion parent = region.getParent(); parent != null; parent = parent.getParent()) {
                if (parent.getFlag(flag) != null) {
                    stateText = lm.raw("flags.state.inherited", "parent", parent.getId());
                    break;
                }
            }
        }

        String displayName = resolveFlagDisplayName(resolved);
        String description = resolveFlagDescription(resolved);

        List<UiText> lore = new ArrayList<>(ChatUi.wrapText(description, ChatUi.SAND, 36));
        lore.add(ChatUi.empty());
        lore.add(ChatUi.loreRail(lm.raw("flags.gui.state-label"), stateText, stateColor));
        lore.add(ChatUi.loreRail(lm.raw("flags.gui.flag-label"), flag.getName(), ChatUi.MUTED));
        if (entry.cost() > 0.0 && economyHook != null && economyHook.isAvailable()) {
            String costText = hasFlagAdminBypass(player)
                    ? lm.raw("flags.gui.cost-free-bypass")
                    : economyHook.format(entry.cost());
            lore.add(ChatUi.loreRail(lm.raw("flags.gui.cost-label"), costText, ChatUi.GOLD));
        }
        lore.add(ChatUi.empty());

        if (!unlocked) {
            lore.add(ChatUi.text(
                    lm.raw("flags.gui.locked-lore", "permission", entry.permission()),
                    ChatUi.CORAL
            ));
            String lockedCmd = plugin.getPluginConfig().getFlagsGuiLockedClickCommand();
            if (lockedCmd != null && !lockedCmd.isBlank()) {
                lore.add(ChatUi.loreAction(lm.raw("common.left-click"), lm.raw("flags.gui.locked-action")));
            }
        } else {
            switch (entry.kind()) {
                case STATE -> {
                    lore.add(ChatUi.loreAction(lm.raw("common.left-click"), lm.raw("flags.gui.action-state-toggle")));
                    lore.add(ChatUi.loreSecondaryAction(lm.raw("common.right-click"), lm.raw("flags.gui.action-reset-default")));
                }
                case WEATHER -> {
                    lore.add(ChatUi.loreAction(lm.raw("common.left-click"), lm.raw("flags.gui.action-weather-cycle")));
                    lore.add(ChatUi.loreSecondaryAction(lm.raw("common.right-click"), lm.raw("flags.gui.action-reset-default")));
                }
                case TIME -> {
                    lore.add(ChatUi.loreAction(lm.raw("common.left-click"), lm.raw("flags.gui.action-time-cycle")));
                    lore.add(ChatUi.loreSecondaryAction(lm.raw("common.right-click"), lm.raw("flags.gui.action-reset-default")));
                }
                case TEXT, TITLE -> {
                    lore.add(ChatUi.loreAction(lm.raw("common.left-click"), lm.raw("flags.gui.action-text-input")));
                    lore.add(ChatUi.loreSecondaryAction(lm.raw("common.right-click"), lm.raw("flags.gui.action-clear-text")));
                }
            }
        }

        return ui.createButton(
                entry.icon(),
                ChatUi.text(displayName, unlocked ? ChatUi.GOLD : ChatUi.MUTED),
                lore,
                glint
        );
    }

    private void openSelectorInventory(Player player, List<OwnedRegionRef> regions, int page) {
        PlatformUi ui = plugin.getPlatformUi();
        LangManager lm = lang();

        int pageSize = INNER_SLOTS.length;
        int totalPages = Math.max(1, (regions.size() + pageSize - 1) / pageSize);
        int safePage = Math.max(0, Math.min(page, totalPages - 1));

        SelectorHolder holder = new SelectorHolder(regions, safePage);
        Inventory inv = ui.createInventory(holder, 54, ChatUi.guiTitle(lm.raw("flags.gui.selector-title")));
        holder.setInventory(inv);

        ui.fillBordered54(inv, flagsConfig.getBorderMaterial(), flagsConfig.getInnerMaterial());

        List<UiText> headerLore = new ArrayList<>();
        for (String line : lm.rawList("flags.gui.selector-header-lore")) {
            headerLore.add(ChatUi.text(line, ChatUi.SAND));
        }
        inv.setItem(4, ui.createButton(
                Material.COMPASS,
                ChatUi.text(lm.raw("flags.gui.selector-header-title", "count", String.valueOf(regions.size())), ChatUi.GOLD),
                headerLore,
                false
        ));

        int start = safePage * pageSize;
        int end = Math.min(regions.size(), start + pageSize);
        for (int i = start; i < end; i++) {
            OwnedRegionRef ref = regions.get(i);
            inv.setItem(INNER_SLOTS[i - start], buildRegionSelectItem(ref));
        }

        if (safePage > 0) {
            inv.setItem(47, ui.createButton(
                    Material.PAPER,
                    ChatUi.text(lm.raw("common.previous-page", "page", String.valueOf(safePage)), ChatUi.CYAN),
                    List.of(ChatUi.loreAction(lm.raw("common.left-click"), lm.raw("flags.gui.prev-page-desc"))),
                    false
            ));
        }
        if (safePage + 1 < totalPages) {
            inv.setItem(51, ui.createButton(
                    Material.PAPER,
                    ChatUi.text(lm.raw("common.next-page", "page", String.valueOf(safePage + 2)), ChatUi.CYAN),
                    List.of(ChatUi.loreAction(lm.raw("common.left-click"), lm.raw("flags.gui.next-page-desc"))),
                    false
            ));
        }

        String backCmd = plugin.getPluginConfig().getFlagsGuiBackCommand();
        if (backCmd != null && !backCmd.isBlank()) {
            inv.setItem(45, ui.createButton(
                    Material.ARROW,
                    ChatUi.text(lm.raw("common.back"), ChatUi.GOLD),
                    List.of(ChatUi.loreAction(lm.raw("common.left-click"), lm.raw("flags.gui.back-desc"))),
                    false
            ));
        }

        inv.setItem(49, ui.createButton(
                Material.BARRIER,
                ChatUi.text(lm.raw("common.close"), ChatUi.CORAL),
                List.of(ChatUi.loreAction(lm.raw("common.left-click"), lm.raw("flags.gui.close-desc"))),
                false
        ));

        plugin.getScheduler().runForPlayer(player, () -> {
            if (!player.isOnline()) {
                return;
            }
            openMenuViewers.add(player.getUniqueId());
            player.openInventory(inv);
            VersionCompat.playSound(player, SOUND_CLICK, 0.65f, 1.0f);
        });
    }

    private ItemStack buildRegionSelectItem(OwnedRegionRef ref) {
        PlatformUi ui = plugin.getPlatformUi();
        LangManager lm = lang();
        ResolvedLayout layout = getLayout();

        ProtectedRegion region = ref.region();
        BlockVector3 min = region.getMinimumPoint();
        BlockVector3 max = region.getMaximumPoint();
        int cx = (WorldGuardCompat.x(min) + WorldGuardCompat.x(max)) / 2;
        int cz = (WorldGuardCompat.z(min) + WorldGuardCompat.z(max)) / 2;
        int configured = countConfiguredManagedFlags(region, layout);

        World world = Bukkit.getWorld(ref.worldName());
        Material icon = Material.GRASS_BLOCK;
        if (world != null) {
            World.Environment env = world.getEnvironment();
            if (env == World.Environment.NETHER) {
                icon = Material.NETHERRACK;
            } else if (env == World.Environment.THE_END) {
                icon = Material.END_STONE;
            }
        }

        List<UiText> lore = new ArrayList<>();
        lore.add(ChatUi.loreRail(lm.raw("flags.gui.world-label"), ref.worldName(), ChatUi.SAND));
        lore.add(ChatUi.loreRail(
                lm.raw("flags.gui.selector-center-label"),
                lm.raw("flags.gui.selector-center-value", "x", String.valueOf(cx), "z", String.valueOf(cz)),
                ChatUi.SAND
        ));
        lore.add(ChatUi.loreRail(
                lm.raw("flags.gui.selector-configured-label"),
                lm.raw("flags.gui.selector-configured-value",
                        "configured", String.valueOf(configured),
                        "total", String.valueOf(layout.flags().size())),
                ChatUi.MINT
        ));
        lore.add(ChatUi.empty());
        lore.add(ChatUi.loreAction(lm.raw("common.left-click"), lm.raw("flags.gui.selector-open-action")));

        return ui.createButton(icon, ChatUi.text(ref.regionId(), ChatUi.GOLD), lore, configured > 0);
    }

    // ─────────────────────────────────────────────────────────────────────
    // Inventory Click & Drag Listeners
    // ─────────────────────────────────────────────────────────────────────

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) {
            return;
        }
        Inventory top = event.getInventory();
        InventoryHolder holder = top.getHolder();
        if (holder instanceof EditorHolder editorHolder) {
            event.setCancelled(true);
            handleEditorClick(player, top, editorHolder, event);
        } else if (holder instanceof SelectorHolder selectorHolder) {
            event.setCancelled(true);
            handleSelectorClick(player, selectorHolder, event);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onInventoryDrag(InventoryDragEvent event) {
        InventoryHolder holder = event.getInventory().getHolder();
        if (holder instanceof EditorHolder || holder instanceof SelectorHolder) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onInventoryClose(InventoryCloseEvent event) {
        InventoryHolder holder = event.getInventory().getHolder();
        if (holder instanceof EditorHolder || holder instanceof SelectorHolder) {
            openMenuViewers.remove(event.getPlayer().getUniqueId());
        }
    }

    private void handleEditorClick(Player player, Inventory top, EditorHolder holder, InventoryClickEvent event) {
        int raw = event.getRawSlot();
        if (raw < 0 || raw >= top.getSize()) {
            return;
        }

        if (raw == 49) {
            plugin.getScheduler().runForPlayer(player, () -> {
                if (player.isOnline()) {
                    VersionCompat.playSound(player, SOUND_CLICK, 0.7f, 0.85f);
                    player.closeInventory();
                }
            });
            return;
        }

        if (raw == 45) {
            String backCmd = plugin.getPluginConfig().getFlagsGuiBackCommand();
            if (backCmd != null && !backCmd.isBlank()) {
                plugin.getScheduler().runForPlayer(player, () -> {
                    if (player.isOnline()) {
                        VersionCompat.playSound(player, SOUND_CLICK, 0.7f, 1.0f);
                        player.closeInventory();
                        dispatchConfiguredCommand(player, backCmd);
                    }
                });
            } else {
                List<OwnedRegionRef> ownList = collectPlayerOwnedRegions(player, false);
                if (ownList.size() > 1) {
                    openSelectorInventory(player, ownList, 0);
                }
            }
            return;
        }

        World world = Bukkit.getWorld(holder.worldName);
        RegionManager rm = WorldGuardCompat.getRegionManager(world);
        ProtectedRegion region = rm != null ? WorldGuardCompat.findRegionCaseInsensitive(rm, holder.regionId) : null;
        if (world == null || region == null || isBlockedRegion(region) || !canEditRegion(player, region)) {
            plugin.getScheduler().runForPlayer(player, () -> {
                if (player.isOnline()) {
                    player.closeInventory();
                    VersionCompat.playSound(player, SOUND_DENY, 0.8f, 1.0f);
                    sendText(player, lang().raw("flags.region-unavailable", "region", holder.regionId), ChatUi.CORAL);
                }
            });
            return;
        }

        ResolvedLayout layout = getLayout();
        if (raw == PREV_PAGE_SLOT && holder.page > 0) {
            holder.page--;
            clearConfirms.remove(player.getUniqueId());
            VersionCompat.playSound(player, SOUND_CLICK, 0.65f, 0.95f);
            renderEditor(top, player, world, region, holder.page);
            return;
        }
        if (raw == NEXT_PAGE_SLOT && holder.page + 1 < layout.pageCount()) {
            holder.page++;
            clearConfirms.remove(player.getUniqueId());
            VersionCompat.playSound(player, SOUND_CLICK, 0.65f, 1.05f);
            renderEditor(top, player, world, region, holder.page);
            return;
        }

        if (raw == 4) {
            if (event.getClick().isRightClick()) {
                List<OwnedRegionRef> ownList = collectPlayerOwnedRegions(player, false);
                if (ownList.size() > 1) {
                    openSelectorInventory(player, ownList, 0);
                }
            } else {
                String targetRegionId = region.getId();
                String targetWorldName = world.getName();
                plugin.getScheduler().runForPlayer(player, () -> {
                    if (player.isOnline()) {
                        VersionCompat.playSound(player, SOUND_CLICK, 0.7f, 1.0f);
                        player.closeInventory();
                        String cmd = player.getWorld().getName().equalsIgnoreCase(targetWorldName)
                                ? "rg info " + targetRegionId
                                : "rg info -w " + targetWorldName + " " + targetRegionId;
                        player.performCommand(cmd);
                    }
                });
            }
            return;
        }

        if (raw == flagsConfig.getResetAllSlot()) {
            handleResetAllClick(player, top, holder.page, world, rm, region);
            return;
        }

        ResolvedFlag resolved = layout.flagAt(holder.page, raw);
        if (resolved == null) {
            return;
        }

        FlagEntry entry = resolved.entry();
        clearConfirms.remove(player.getUniqueId());

        if (!hasFlagPermission(player, resolved)) {
            String lockedCmd = plugin.getPluginConfig().getFlagsGuiLockedClickCommand();
            plugin.getScheduler().runForPlayer(player, () -> {
                if (!player.isOnline()) {
                    return;
                }
                VersionCompat.playSound(player, SOUND_LOCKED, 0.75f, 0.85f);
                sendText(player, lang().raw("flags.locked-click",
                        "flag", resolveFlagDisplayName(resolved),
                        "permission", entry.permission()), ChatUi.CORAL);
                if (lockedCmd != null && !lockedCmd.isBlank()) {
                    player.closeInventory();
                    dispatchConfiguredCommand(player, lockedCmd);
                }
            });
            return;
        }

        boolean rightClick = event.getClick().isRightClick();
        if (rightClick) {
            if (region.getFlag(resolved.flag()) == null) {
                VersionCompat.playSound(player, SOUND_CLICK, 0.55f, 0.9f);
                return;
            }
            if (!chargeIfRequired(player, entry, true)) {
                return;
            }
            clearSingleFlag(region, resolved.flag());
            saveAndRefresh(rm, world, region);
            VersionCompat.playSound(player, SOUND_RESET_SINGLE, 0.55f, 0.9f);
            renderEditor(top, player, world, region, holder.page);
            return;
        }

        switch (entry.kind()) {
            case STATE -> {
                if (!(resolved.flag() instanceof StateFlag sf)) {
                    return;
                }
                if (!chargeIfRequired(player, entry, false)) {
                    return;
                }
                StateFlag.State cur = region.getFlag(sf);
                StateFlag.State next = (cur == null || cur == StateFlag.State.DENY)
                        ? StateFlag.State.ALLOW
                        : StateFlag.State.DENY;
                region.setFlag(sf, next);
                saveAndRefresh(rm, world, region);
                VersionCompat.playSound(player, SOUND_CLICK, 0.7f, next == StateFlag.State.ALLOW ? 1.2f : 0.85f);
                renderEditor(top, player, world, region, holder.page);
            }
            case WEATHER -> {
                RegistryFlag<WeatherType> wf = asWeatherFlag(resolved.flag());
                if (wf == null) {
                    return;
                }
                if (!chargeIfRequired(player, entry, false)) {
                    return;
                }
                WeatherType cur = region.getFlag(wf);
                WeatherType next = nextWeatherPreset(cur);
                region.setFlag(wf, next);
                saveAndRefresh(rm, world, region);
                VersionCompat.playSound(player, SOUND_CLICK, 0.7f, 1.15f);
                renderEditor(top, player, world, region, holder.page);
            }
            case TIME -> {
                if (!(resolved.flag() instanceof StringFlag tf)) {
                    return;
                }
                if (!chargeIfRequired(player, entry, false)) {
                    return;
                }
                String cur = region.getFlag(tf);
                String next = nextTimePreset(cur);
                region.setFlag(tf, next);
                saveAndRefresh(rm, world, region);
                VersionCompat.playSound(player, SOUND_CLICK, 0.7f, 1.15f);
                renderEditor(top, player, world, region, holder.page);
            }
            case TEXT, TITLE -> {
                if (!(resolved.flag() instanceof StringFlag)) {
                    return;
                }
                if (requiresPayment(player, entry, false) && !economyHook.has(player, entry.cost())) {
                    VersionCompat.playSound(player, SOUND_DENY, 0.8f, 1.0f);
                    sendText(player, lang().raw("flags.economy.not-enough",
                            "cost", economyHook.format(entry.cost()),
                            "flag", resolveFlagDisplayName(entry)), ChatUi.CORAL);
                    return;
                }
                startChatInputPrompt(player, world.getName(), region.getId(), resolved, holder.page);
            }
        }
    }

    private void handleResetAllClick(
            Player player,
            Inventory top,
            int page,
            World world,
            RegionManager rm,
            ProtectedRegion region
    ) {
        UUID uuid = player.getUniqueId();
        String rKey = regionKey(world.getName(), region.getId());
        long now = System.currentTimeMillis();
        long confirmDurationMs = Math.max(1L, plugin.getPluginConfig().getClearConfirmSeconds()) * 1000L;

        ClearConfirm prev = clearConfirms.get(uuid);
        if (prev == null || !prev.regionKey().equals(rKey) || now > prev.expiresAtMs()) {
            clearConfirms.put(uuid, new ClearConfirm(rKey, now + confirmDurationMs));
            VersionCompat.playSound(player, SOUND_CONFIRM, 0.6f, 0.9f);
            renderEditor(top, player, world, region, page);
            return;
        }
        clearConfirms.remove(uuid);

        List<ResolvedFlag> toClear = new ArrayList<>();
        double totalCost = 0.0;
        for (ResolvedFlag resolved : getLayout().flags()) {
            if (!hasFlagPermission(player, resolved)) {
                continue;
            }
            if (region.getFlag(resolved.flag()) != null) {
                toClear.add(resolved);
                if (requiresPayment(player, resolved.entry(), true)) {
                    totalCost += resolved.entry().cost();
                }
            }
        }

        if (toClear.isEmpty()) {
            VersionCompat.playSound(player, SOUND_CLICK, 0.6f, 0.9f);
            sendText(player, lang().raw("flags.reset-all-none", "region", region.getId()), ChatUi.SAND);
            renderEditor(top, player, world, region, page);
            return;
        }

        if (totalCost > 0.0) {
            if (!economyHook.has(player, totalCost)) {
                VersionCompat.playSound(player, SOUND_DENY, 0.8f, 1.0f);
                sendText(player, lang().raw("flags.economy.not-enough",
                        "cost", economyHook.format(totalCost),
                        "flag", lang().raw("flags.gui.reset-all-title")), ChatUi.CORAL);
                renderEditor(top, player, world, region, page);
                return;
            }
            if (!economyHook.withdraw(player, totalCost)) {
                VersionCompat.playSound(player, SOUND_DENY, 0.8f, 1.0f);
                sendText(player, lang().raw("flags.economy.withdraw-failed",
                        "cost", economyHook.format(totalCost),
                        "flag", lang().raw("flags.gui.reset-all-title")), ChatUi.CORAL);
                renderEditor(top, player, world, region, page);
                return;
            }
            sendText(player, lang().raw("flags.economy.charged-reset-all",
                    "cost", economyHook.format(totalCost),
                    "count", String.valueOf(toClear.size())), ChatUi.GOLD);
        }

        for (ResolvedFlag resolved : toClear) {
            clearSingleFlag(region, resolved.flag());
        }
        saveAndRefresh(rm, world, region);
        VersionCompat.playSound(player, SOUND_RESET_ALL, 0.9f, 1.0f);
        sendText(player, lang().raw("flags.reset-all-done",
                "region", region.getId(),
                "count", String.valueOf(toClear.size())), ChatUi.MINT);
        renderEditor(top, player, world, region, page);
    }

    private void handleSelectorClick(Player player, SelectorHolder holder, InventoryClickEvent event) {
        int raw = event.getRawSlot();
        if (raw < 0 || raw >= 54) {
            return;
        }
        if (raw == 49) {
            plugin.getScheduler().runForPlayer(player, () -> {
                if (player.isOnline()) {
                    VersionCompat.playSound(player, SOUND_CLICK, 0.7f, 0.85f);
                    player.closeInventory();
                }
            });
            return;
        }
        if (raw == 45) {
            String backCmd = plugin.getPluginConfig().getFlagsGuiBackCommand();
            if (backCmd != null && !backCmd.isBlank()) {
                plugin.getScheduler().runForPlayer(player, () -> {
                    if (player.isOnline()) {
                        VersionCompat.playSound(player, SOUND_CLICK, 0.7f, 1.0f);
                        player.closeInventory();
                        dispatchConfiguredCommand(player, backCmd);
                    }
                });
            }
            return;
        }
        if (raw == 47 && holder.page > 0) {
            openSelectorInventory(player, holder.regions, holder.page - 1);
            return;
        }
        int pageSize = INNER_SLOTS.length;
        int totalPages = Math.max(1, (holder.regions.size() + pageSize - 1) / pageSize);
        if (raw == 51 && holder.page + 1 < totalPages) {
            openSelectorInventory(player, holder.regions, holder.page + 1);
            return;
        }

        int slotIndex = indexOfInnerSlot(raw);
        if (slotIndex < 0) {
            return;
        }
        int listIdx = holder.page * pageSize + slotIndex;
        if (listIdx >= holder.regions.size()) {
            return;
        }
        OwnedRegionRef ref = holder.regions.get(listIdx);
        openEditorForRef(player, ref.worldName(), ref.regionId());
    }

    // ─────────────────────────────────────────────────────────────────────
    // Safe Chat Input via ChatInputService (Paper AsyncChatEvent + Spigot fallback)
    // ─────────────────────────────────────────────────────────────────────

    private void startChatInputPrompt(
            Player player,
            String worldName,
            String regionId,
            ResolvedFlag resolved,
            int returnPage
    ) {
        UUID uuid = player.getUniqueId();
        PendingFlagInput pending = new PendingFlagInput(worldName, regionId, resolved, returnPage);
        pendingInputs.put(uuid, pending);

        long timeoutSeconds = Math.max(5, plugin.getPluginConfig().getChatInputTimeoutSeconds());
        long timeoutMs = timeoutSeconds * 1000L;
        int maxLen = Math.max(1, plugin.getPluginConfig().getMaxChatTextLength());

        plugin.getChatInputService().awaitInput(
                player,
                timeoutMs,
                rawText -> applyChatInput(uuid, pending, rawText),
                () -> handleChatTimeout(uuid, pending)
        );

        plugin.getScheduler().runForPlayer(player, () -> {
            if (!player.isOnline()) {
                return;
            }
            player.closeInventory();
            VersionCompat.playSound(player, SOUND_PROMPT, 0.65f, 1.2f);
            PlatformUi ui = plugin.getPlatformUi();
            LangManager lm = lang();
            String flagTitle = resolveFlagDisplayName(resolved.entry());

            ui.sendMessage(player, ChatUi.header(
                    lm.raw("flags.input.prompt-title"),
                    ChatUi.text(flagTitle + " · " + regionId, ChatUi.SAND)
            ));
            ui.sendMessage(player, ChatUi.railText(
                    lm.raw("flags.input.prompt-body",
                            "max", String.valueOf(maxLen),
                            "seconds", String.valueOf(timeoutSeconds)),
                    ChatUi.SAND
            ));
            if (resolved.entry().kind() == FlagKind.TITLE) {
                ui.sendMessage(player, ChatUi.rail(
                        lm.raw("flags.input.prompt-title-hint-label"),
                        lm.raw("flags.input.prompt-title-hint-desc"),
                        ChatUi.CYAN
                ));
            }
            ui.sendMessage(player, ChatUi.actions(
                    ChatUi.pillRun(
                            lm.raw("flags.input.cancel-btn"),
                            ChatUi.CORAL,
                            "/rgflags cancel",
                            lm.raw("flags.input.cancel-hover")
                    )
            ));
        });
    }

    private void handleChatTimeout(UUID uuid, PendingFlagInput pending) {
        if (!pendingInputs.remove(uuid, pending)) {
            return;
        }
        Player player = Bukkit.getPlayer(uuid);
        if (player == null || !player.isOnline()) {
            return;
        }
        plugin.getScheduler().runForPlayer(player, () -> {
            if (!player.isOnline()) {
                return;
            }
            VersionCompat.playSound(player, SOUND_CLICK, 0.6f, 0.85f);
            sendText(player, lang().raw("flags.input.timeout",
                    "flag", resolveFlagDisplayName(pending.resolved().entry())), ChatUi.MUTED);
        });
    }

    private void applyChatInput(UUID uuid, PendingFlagInput pending, String rawText) {
        if (!pendingInputs.remove(uuid, pending)) {
            return;
        }
        Player player = Bukkit.getPlayer(uuid);
        if (player == null || !player.isOnline()) {
            return;
        }

        plugin.getScheduler().runForPlayer(player, () -> {
            if (!player.isOnline()) {
                return;
            }
            String trimmed = rawText != null ? rawText.trim() : "";
            if (trimmed.isEmpty() || isCancelWord(trimmed)) {
                VersionCompat.playSound(player, SOUND_CLICK, 0.7f, 0.9f);
                sendText(player, lang().raw("flags.input.cancelled",
                        "flag", resolveFlagDisplayName(pending.resolved().entry())), ChatUi.MUTED);
                if (canOpenInContext(player, false)) {
                    openEditorForRef(player, pending.worldName(), pending.regionId(), pending.returnPage());
                }
                return;
            }

            World world = Bukkit.getWorld(pending.worldName());
            RegionManager rm = WorldGuardCompat.getRegionManager(world);
            ProtectedRegion region = rm != null ? WorldGuardCompat.findRegionCaseInsensitive(rm, pending.regionId()) : null;
            if (world == null || region == null || isBlockedRegion(region) || !canEditRegion(player, region)) {
                sendText(player, lang().raw("flags.region-unavailable", "region", pending.regionId()), ChatUi.CORAL);
                return;
            }

            FlagEntry entry = pending.resolved().entry();
            if (!hasFlagPermission(player, pending.resolved())) {
                sendText(player, lang().raw("common.no-permission"), ChatUi.CORAL);
                return;
            }

            if (!(pending.resolved().flag() instanceof StringFlag strFlag)) {
                return;
            }

            int maxLen = Math.max(1, plugin.getPluginConfig().getMaxChatTextLength());
            String sanitized = sanitizeFlagText(trimmed, entry.kind() == FlagKind.TITLE, maxLen);
            if (sanitized.isBlank()) {
                sendText(player, lang().raw("flags.input.empty"), ChatUi.CORAL);
                openEditorInventory(player, world.getName(), region.getId(), pending.returnPage());
                return;
            }

            if (!chargeIfRequired(player, entry, false)) {
                openEditorInventory(player, world.getName(), region.getId(), pending.returnPage());
                return;
            }

            String finalValue = sanitized;
            try {
                FlagContext.FlagContextBuilder builder = FlagContext.create().setInput(sanitized);
                LocalPlayer lp = WorldGuardCompat.wrapPlayer(player);
                if (lp != null) {
                    builder.setSender(lp);
                }
                finalValue = strFlag.parseInput(builder.build());
            } catch (InvalidFlagFormat ignored) {
                finalValue = sanitized;
            }

            region.setFlag(strFlag, finalValue);
            saveAndRefresh(rm, world, region);
            VersionCompat.playSound(player, SOUND_SUCCESS, 0.65f, 1.35f);
            sendText(player, lang().raw("flags.input.updated",
                    "flag", resolveFlagDisplayName(entry),
                    "region", region.getId()), ChatUi.MINT);
            if (canOpenInContext(player, false)) {
                openEditorInventory(player, world.getName(), region.getId(), pending.returnPage());
            }
        });
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        UUID uuid = event.getPlayer().getUniqueId();
        openMenuViewers.remove(uuid);
        if (pendingInputs.remove(uuid) != null) {
            plugin.getChatInputService().cancelInput(uuid);
        }
        clearConfirms.remove(uuid);
    }

    @EventHandler
    public void onPlayerChangedWorld(PlayerChangedWorldEvent event) {
        UUID uuid = event.getPlayer().getUniqueId();
        if (pendingInputs.remove(uuid) != null) {
            plugin.getChatInputService().cancelInput(uuid);
        }
        clearConfirms.remove(uuid);
    }

    // ─────────────────────────────────────────────────────────────────────
    // Economy, Permissions, WorldGuard & Utility Helpers
    // ─────────────────────────────────────────────────────────────────────

    private boolean requiresPayment(Player player, FlagEntry entry, boolean isReset) {
        if (entry == null || entry.cost() <= 0.0) {
            return false;
        }
        if (economyHook == null || !economyHook.isAvailable()) {
            return false;
        }
        if (hasFlagAdminBypass(player)) {
            return false;
        }
        return !isReset || flagsConfig.isChargeOnReset();
    }

    private boolean chargeIfRequired(Player player, FlagEntry entry, boolean isReset) {
        if (!requiresPayment(player, entry, isReset)) {
            return true;
        }
        String formattedCost = economyHook.format(entry.cost());
        String flagTitle = resolveFlagDisplayName(entry);
        if (!economyHook.has(player, entry.cost())) {
            VersionCompat.playSound(player, SOUND_DENY, 0.8f, 1.0f);
            sendText(player, lang().raw("flags.economy.not-enough",
                    "cost", formattedCost,
                    "flag", flagTitle), ChatUi.CORAL);
            return false;
        }
        if (!economyHook.withdraw(player, entry.cost())) {
            VersionCompat.playSound(player, SOUND_DENY, 0.8f, 1.0f);
            sendText(player, lang().raw("flags.economy.withdraw-failed",
                    "cost", formattedCost,
                    "flag", flagTitle), ChatUi.CORAL);
            return false;
        }
        sendText(player, lang().raw("flags.economy.charged",
                "cost", formattedCost,
                "flag", flagTitle), ChatUi.GOLD);
        return true;
    }

    private boolean canOpenInContext(Player player, boolean sendFeedback) {
        if (player == null) {
            return false;
        }
        World world = player.getWorld();
        if (!plugin.getPluginConfig().isWorldAllowed(world.getName()) && !hasAdminRegionBypass(player)) {
            if (sendFeedback) {
                VersionCompat.playSound(player, SOUND_DENY, 0.8f, 1.0f);
                sendText(player, lang().raw("common.world-disabled"), ChatUi.CORAL);
            }
            return false;
        }
        return true;
    }

    private OwnedRegionRef findHighestEditableAt(Player player, Location loc) {
        if (loc == null || loc.getWorld() == null) {
            return null;
        }
        World world = loc.getWorld();
        if (!plugin.getPluginConfig().isWorldAllowed(world.getName()) && !hasAdminRegionBypass(player)) {
            return null;
        }
        RegionManager rm = WorldGuardCompat.getRegionManager(world);
        if (rm == null) {
            return null;
        }
        ApplicableRegionSet set = rm.getApplicableRegions(
                BlockVector3.at(loc.getBlockX(), loc.getBlockY(), loc.getBlockZ())
        );
        List<ProtectedRegion> candidates = new ArrayList<>();
        for (ProtectedRegion region : set) {
            if (!isBlockedRegion(region) && canEditRegion(player, region)) {
                candidates.add(region);
            }
        }
        if (candidates.isEmpty()) {
            return null;
        }
        candidates.sort(Comparator.comparingInt(ProtectedRegion::getPriority).reversed());
        ProtectedRegion best = candidates.get(0);
        return new OwnedRegionRef(world.getName(), best.getId(), best);
    }

    private OwnedRegionRef findEditableById(Player player, String regionId) {
        if (player == null || regionId == null || regionId.isBlank()) {
            return null;
        }
        for (World world : orderedAllowedWorlds(player)) {
            RegionManager rm = WorldGuardCompat.getRegionManager(world);
            if (rm == null) {
                continue;
            }
            ProtectedRegion region = WorldGuardCompat.findRegionCaseInsensitive(rm, regionId);
            if (region != null && !isBlockedRegion(region) && canEditRegion(player, region)) {
                return new OwnedRegionRef(world.getName(), region.getId(), region);
            }
        }
        return null;
    }

    private List<OwnedRegionRef> collectPlayerOwnedRegions(Player player, boolean includeAdminFallback) {
        List<OwnedRegionRef> out = new ArrayList<>();
        if (player == null) {
            return out;
        }
        LocalPlayer lp = WorldGuardCompat.wrapPlayer(player);
        UUID uuid = player.getUniqueId();
        boolean isStaff = hasAdminRegionBypass(player);

        for (World world : orderedAllowedWorlds(player)) {
            RegionManager rm = WorldGuardCompat.getRegionManager(world);
            if (rm == null) {
                continue;
            }
            List<ProtectedRegion> worldOwned = new ArrayList<>();
            for (ProtectedRegion region : rm.getRegions().values()) {
                if (isBlockedRegion(region)) {
                    continue;
                }
                if (WorldGuardCompat.isOwner(region, player, lp)) {
                    worldOwned.add(region);
                }
            }
            worldOwned.sort(Comparator.comparing(ProtectedRegion::getId, String.CASE_INSENSITIVE_ORDER));
            for (ProtectedRegion region : worldOwned) {
                out.add(new OwnedRegionRef(world.getName(), region.getId(), region));
            }
        }

        if (out.isEmpty() && isStaff && includeAdminFallback) {
            World current = player.getWorld();
            if (plugin.getPluginConfig().isWorldAllowed(current.getName()) || isStaff) {
                RegionManager rm = WorldGuardCompat.getRegionManager(current);
                if (rm != null) {
                    List<ProtectedRegion> allInWorld = new ArrayList<>();
                    for (ProtectedRegion region : rm.getRegions().values()) {
                        if (!isBlockedRegion(region)) {
                            allInWorld.add(region);
                        }
                    }
                    allInWorld.sort(Comparator.comparing(ProtectedRegion::getId, String.CASE_INSENSITIVE_ORDER));
                    for (ProtectedRegion region : allInWorld) {
                        out.add(new OwnedRegionRef(current.getName(), region.getId(), region));
                    }
                }
            }
        }
        return out;
    }

    private List<World> orderedAllowedWorlds(Player player) {
        PluginConfig config = plugin.getPluginConfig();
        boolean bypass = hasAdminRegionBypass(player);
        List<World> worlds = new ArrayList<>();
        World current = player != null ? player.getWorld() : null;
        if (current != null && (bypass || config.isWorldAllowed(current.getName()))) {
            worlds.add(current);
        }
        for (World w : Bukkit.getWorlds()) {
            if (w.equals(current)) {
                continue;
            }
            if (bypass || config.isWorldAllowed(w.getName())) {
                worlds.add(w);
            }
        }
        return worlds;
    }

    private boolean isBlockedRegion(ProtectedRegion region) {
        return region == null || plugin.getPluginConfig().isRegionBlocked(region.getId());
    }

    private boolean canEditRegion(Player player, ProtectedRegion region) {
        if (player == null || region == null) {
            return false;
        }
        if (hasAdminRegionBypass(player)) {
            return true;
        }
        LocalPlayer lp = WorldGuardCompat.wrapPlayer(player);
        return WorldGuardCompat.isOwner(region, player, lp);
    }

    private static boolean hasAdminRegionBypass(Player player) {
        return player != null && (player.isOp()
                || player.hasPermission("regionblockacl.bypass")
                || player.hasPermission("regionblockacl.admin")
                || player.hasPermission("worldguard.region.bypass.*")
                || player.hasPermission("worldguard.region.flag.regions.*"));
    }

    private static boolean hasFlagAdminBypass(Player player) {
        return player != null && (player.isOp()
                || player.hasPermission("regionblockacl.bypass")
                || player.hasPermission("regionblockacl.admin")
                || player.hasPermission("regionblockacl.flag.*"));
    }

    private boolean hasFlagPermission(Player player, ResolvedFlag resolved) {
        if (player == null || resolved == null) {
            return false;
        }
        if (hasFlagAdminBypass(player)) {
            return true;
        }
        FlagEntry entry = resolved.entry();
        String customPerm = entry.permission();
        if (customPerm != null && !customPerm.isBlank() && player.hasPermission(customPerm)) {
            return true;
        }
        String wgName = resolved.flag().getName().toLowerCase(Locale.ROOT);
        if (!wgName.equals(entry.normalizedFlagName())
                && player.hasPermission("regionblockacl.flag." + wgName)) {
            return true;
        }
        if (flagsConfig.isCheckWorldGuardPermissions()) {
            if (player.hasPermission("worldguard.region.flag.flags.*")) {
                return true;
            }
            String base = "worldguard.region.flag.flags." + wgName;
            return player.hasPermission(base + ".*")
                    || player.hasPermission(base + ".own.*")
                    || player.hasPermission(base + ".owner.*");
        }
        return false;
    }

    private ResolvedLayout getLayout() {
        ResolvedLayout current = this.cachedLayout;
        if (current != null) {
            return current;
        }
        ResolvedLayout built = resolveLayout();
        this.cachedLayout = built;
        return built;
    }

    private ResolvedLayout resolveLayout() {
        List<ResolvedFlag> resolvedList = new ArrayList<>();
        Map<Integer, Map<Integer, ResolvedFlag>> byPage = new LinkedHashMap<>();
        int maxPage = 0;
        if (!WorldGuardCompat.isAvailable()) {
            return new ResolvedLayout(List.of(), Map.of(), 1);
        }
        for (FlagEntry entry : flagsConfig.getEntries()) {
            String lookupName = entry.normalizedFlagName();
            Flag<?> wgFlag = WorldGuardCompat.getFlagByName(lookupName);
            if (wgFlag == null || !isCompatibleFlagType(entry.kind(), wgFlag)) {
                String alias = FLAG_NAME_ALIASES.get(lookupName);
                if (alias != null) {
                    Flag<?> aliasFlag = WorldGuardCompat.getFlagByName(alias);
                    if (aliasFlag != null && isCompatibleFlagType(entry.kind(), aliasFlag)) {
                        wgFlag = aliasFlag;
                    }
                }
            }
            if (wgFlag == null) {
                // Silently skip flags unavailable on this server's WorldGuard version.
                continue;
            }
            if (!isCompatibleFlagType(entry.kind(), wgFlag)) {
                plugin.getLogger().warning("[FlagsGUI] Flag '" + entry.flagName()
                        + "' has incompatible WorldGuard type for kind " + entry.kind() + "; skipping.");
                continue;
            }
            ResolvedFlag resolved = new ResolvedFlag(entry, wgFlag);
            resolvedList.add(resolved);
            byPage.computeIfAbsent(entry.page(), k -> new LinkedHashMap<>()).put(entry.slot(), resolved);
            if (entry.page() > maxPage) {
                maxPage = entry.page();
            }
        }
        Map<Integer, Map<Integer, ResolvedFlag>> immutablePages = new LinkedHashMap<>();
        for (Map.Entry<Integer, Map<Integer, ResolvedFlag>> e : byPage.entrySet()) {
            immutablePages.put(e.getKey(), Map.copyOf(e.getValue()));
        }
        return new ResolvedLayout(List.copyOf(resolvedList), Map.copyOf(immutablePages), Math.max(1, maxPage + 1));
    }

    private static boolean isCompatibleFlagType(FlagKind kind, Flag<?> flag) {
        return switch (kind) {
            case STATE -> flag instanceof StateFlag;
            case WEATHER -> flag instanceof RegistryFlag<?>;
            case TIME, TEXT, TITLE -> flag instanceof StringFlag;
        };
    }

    @SuppressWarnings("unchecked")
    private static RegistryFlag<WeatherType> asWeatherFlag(Flag<?> flag) {
        if (!(flag instanceof RegistryFlag<?>)) {
            return null;
        }
        return (RegistryFlag<WeatherType>) flag;
    }

    private void saveAndRefresh(RegionManager rm, World world, ProtectedRegion region) {
        WorldGuardCompat.saveRegionManager(rm, plugin.getLogger(), region != null ? region.getId() : "?");
        WorldGuardCompat.refreshSessionsInRegion(world, region);
    }

    private static void clearSingleFlag(ProtectedRegion region, Flag<?> flag) {
        clearFlagValue(region, flag);
        if (flag.getRegionGroupFlag() != null) {
            clearFlagValue(region, flag.getRegionGroupFlag());
        }
    }

    private static <V> void clearFlagValue(ProtectedRegion region, Flag<V> flag) {
        region.setFlag(flag, null);
    }

    private static int countConfiguredManagedFlags(ProtectedRegion region, ResolvedLayout layout) {
        int count = 0;
        for (ResolvedFlag resolved : layout.flags()) {
            if (region.getFlag(resolved.flag()) != null) {
                count++;
            }
        }
        return count;
    }

    private static WeatherType nextWeatherPreset(WeatherType cur) {
        if (WeatherTypes.CLEAR.equals(cur)) {
            return WeatherTypes.RAIN;
        }
        if (WeatherTypes.RAIN.equals(cur)) {
            return WeatherTypes.THUNDER_STORM;
        }
        return WeatherTypes.CLEAR;
    }

    private String weatherLabel(WeatherType type) {
        if (WeatherTypes.CLEAR.equals(type)) {
            return lang().raw("flags.weather.clear");
        }
        if (WeatherTypes.RAIN.equals(type)) {
            return lang().raw("flags.weather.rain");
        }
        if (WeatherTypes.THUNDER_STORM.equals(type)) {
            return lang().raw("flags.weather.thunder");
        }
        return type != null ? type.getName() : lang().raw("flags.state.default");
    }

    private String nextTimePreset(String cur) {
        List<TimePreset> presets = flagsConfig.getTimePresets();
        if (presets.isEmpty()) {
            return "1000";
        }
        if (cur != null) {
            String trimmed = cur.trim();
            for (int i = 0; i < presets.size(); i++) {
                if (presets.get(i).tickValue().equals(trimmed)) {
                    return presets.get((i + 1) % presets.size()).tickValue();
                }
            }
        }
        return presets.get(0).tickValue();
    }

    private String timeLabel(String value) {
        if (value == null) {
            return lang().raw("flags.state.default");
        }
        String trimmed = value.trim();
        for (TimePreset preset : flagsConfig.getTimePresets()) {
            if (preset.tickValue().equals(trimmed)) {
                if (preset.labelOverride() != null && !preset.labelOverride().isBlank()) {
                    return preset.labelOverride();
                }
                if (preset.labelKey() != null && !preset.labelKey().isBlank()) {
                    String localized = lang().raw(preset.labelKey());
                    if (localized != null && !localized.isBlank() && !localized.equals(preset.labelKey())) {
                        return localized;
                    }
                }
                return preset.tickValue();
            }
        }
        Optional<String> clock = MinecraftTimeFormatter.formatTicksToClock(trimmed);
        if (clock.isPresent()) {
            return lang().raw("flags.time.custom-clock", "time", clock.get());
        }
        return lang().raw("flags.time.custom", "ticks", trimmed);
    }

    private String resolveFlagDisplayName(ResolvedFlag resolved) {
        FlagEntry entry = resolved.entry();
        if (entry.displayNameOverride() != null && !entry.displayNameOverride().isBlank()) {
            return entry.displayNameOverride();
        }
        String key = "flags.items." + entry.normalizedFlagName() + ".name";
        String localized = lang().raw(key);
        if (localized != null && !localized.isBlank() && !localized.equals(key)) {
            return localized;
        }
        String wgKey = "flags.items." + resolved.flag().getName().toLowerCase(Locale.ROOT) + ".name";
        String wgLocalized = lang().raw(wgKey);
        if (wgLocalized != null && !wgLocalized.isBlank() && !wgLocalized.equals(wgKey)) {
            return wgLocalized;
        }
        return humanizeFlagName(resolved.flag().getName());
    }

    private String resolveFlagDescription(ResolvedFlag resolved) {
        FlagEntry entry = resolved.entry();
        if (entry.descriptionOverride() != null && !entry.descriptionOverride().isBlank()) {
            return entry.descriptionOverride();
        }
        String key = "flags.items." + entry.normalizedFlagName() + ".description";
        String localized = lang().raw(key);
        if (localized != null && !localized.isBlank() && !localized.equals(key)) {
            return localized;
        }
        String wgKey = "flags.items." + resolved.flag().getName().toLowerCase(Locale.ROOT) + ".description";
        String wgLocalized = lang().raw(wgKey);
        if (wgLocalized != null && !wgLocalized.isBlank() && !wgLocalized.equals(wgKey)) {
            return wgLocalized;
        }
        return lang().raw("flags.default-description", "flag", resolved.flag().getName());
    }

    private String resolveFlagDisplayName(FlagEntry entry) {
        if (entry.displayNameOverride() != null && !entry.displayNameOverride().isBlank()) {
            return entry.displayNameOverride();
        }
        String key = "flags.items." + entry.normalizedFlagName() + ".name";
        String localized = lang().raw(key);
        if (localized != null && !localized.isBlank() && !localized.equals(key)) {
            return localized;
        }
        String alias = FLAG_NAME_ALIASES.get(entry.normalizedFlagName());
        if (alias != null) {
            String aliasKey = "flags.items." + alias + ".name";
            String aliasLocalized = lang().raw(aliasKey);
            if (aliasLocalized != null && !aliasLocalized.isBlank() && !aliasLocalized.equals(aliasKey)) {
                return aliasLocalized;
            }
        }
        return humanizeFlagName(entry.flagName());
    }

    private static String humanizeFlagName(String flagName) {
        String[] parts = flagName.replace('_', '-').split("-");
        StringBuilder sb = new StringBuilder();
        for (String part : parts) {
            if (part.isEmpty()) {
                continue;
            }
            if (sb.length() > 0) {
                sb.append(' ');
            }
            sb.append(Character.toUpperCase(part.charAt(0)));
            if (part.length() > 1) {
                sb.append(part.substring(1).toLowerCase(Locale.ROOT));
            }
        }
        return sb.length() > 0 ? sb.toString() : flagName;
    }

    private void dispatchConfiguredCommand(Player player, String template) {
        if (template == null || template.isBlank()) {
            return;
        }
        String resolved = template.trim().replace("{player}", player.getName());
        boolean asConsole = false;
        if (resolved.toLowerCase(Locale.ROOT).startsWith("console:")) {
            asConsole = true;
            resolved = resolved.substring("console:".length()).trim();
        }
        if (resolved.startsWith("/")) {
            resolved = resolved.substring(1).trim();
        }
        if (resolved.isEmpty()) {
            return;
        }
        String finalCmd = resolved;
        if (asConsole) {
            plugin.getScheduler().runGlobal(() -> Bukkit.dispatchCommand(Bukkit.getConsoleSender(), finalCmd));
        } else {
            plugin.getScheduler().runForPlayer(player, () -> {
                if (player.isOnline()) {
                    player.performCommand(finalCmd);
                }
            });
        }
    }

    private boolean isCancelWord(String input) {
        if ("cancel".equalsIgnoreCase(input)) {
            return true;
        }
        String localized = lang().raw("flags.input.cancel-keyword");
        return localized != null && !localized.isBlank() && localized.equalsIgnoreCase(input);
    }

    private static String sanitizeFlagText(String input, boolean isTitle, int maxLen) {
        if (input == null) {
            return "";
        }
        String noObfuscate = OBFUSCATION_PATTERN.matcher(input).replaceAll("");
        StringBuilder sb = new StringBuilder(noObfuscate.length());
        for (int i = 0; i < noObfuscate.length(); ) {
            int cp = noObfuscate.codePointAt(i);
            i += Character.charCount(cp);
            if (cp == 0xFE0F || Character.isSupplementaryCodePoint(cp)) {
                continue;
            }
            if (cp == '\r' || cp == '\n' || cp == '\t') {
                sb.append(' ');
                continue;
            }
            if (!Character.isISOControl(cp)) {
                sb.appendCodePoint(cp);
            }
        }
        String cleaned = sb.toString().trim().replaceAll(" {2,}", " ");
        if (cleaned.length() > maxLen) {
            cleaned = cleaned.substring(0, maxLen).trim();
        }
        if (isTitle) {
            int pipe = cleaned.indexOf('|');
            if (pipe >= 0) {
                String line1 = cleaned.substring(0, pipe).trim();
                String line2 = cleaned.substring(pipe + 1).replace('|', ' ').trim();
                cleaned = line2.isEmpty() ? line1 : (line1 + "\n" + line2);
            }
        }
        return cleaned;
    }

    private String formatPreviewValue(String raw) {
        if (raw == null || raw.isBlank()) {
            return lang().raw("flags.state.unset");
        }
        String plain = LEGACY_CODE_PATTERN.matcher(raw).replaceAll("")
                .replace('\n', '|')
                .replace('\r', ' ')
                .trim();
        if (plain.isEmpty()) {
            plain = raw.replace('\n', '|').trim();
        }
        if (plain.length() > 28) {
            return plain.substring(0, 27) + "…";
        }
        return plain;
    }

    private static String regionKey(String worldName, String regionId) {
        return worldName.toLowerCase(Locale.ROOT) + ":" + regionId.toLowerCase(Locale.ROOT);
    }

    private static int indexOfInnerSlot(int rawSlot) {
        for (int i = 0; i < INNER_SLOTS.length; i++) {
            if (INNER_SLOTS[i] == rawSlot) {
                return i;
            }
        }
        return -1;
    }

    private LangManager lang() {
        return plugin.getLangManager();
    }

    private void sendText(Player player, String message, String hexColor) {
        plugin.getPlatformUi().sendMessage(player, ChatUi.text(message, hexColor));
    }

    private static final class EditorHolder implements InventoryHolder {
        final String worldName;
        final String regionId;
        int page;
        private Inventory inventory;

        EditorHolder(String worldName, String regionId, int page) {
            this.worldName = worldName;
            this.regionId = regionId;
            this.page = page;
        }

        void setInventory(Inventory inventory) {
            this.inventory = inventory;
        }

        @Override
        public Inventory getInventory() {
            return inventory;
        }
    }

    private static final class SelectorHolder implements InventoryHolder {
        final List<OwnedRegionRef> regions;
        final int page;
        private Inventory inventory;

        SelectorHolder(List<OwnedRegionRef> regions, int page) {
            this.regions = regions;
            this.page = page;
        }

        void setInventory(Inventory inventory) {
            this.inventory = inventory;
        }

        @Override
        public Inventory getInventory() {
            return inventory;
        }
    }
}
