package com.kasper.regionblockacl.acl;

import com.kasper.regionblockacl.RegionBlockAclPlugin;
import com.kasper.regionblockacl.common.model.AccessMode;
import com.kasper.regionblockacl.common.model.BlockCoord;
import com.kasper.regionblockacl.common.model.BlockRule;
import com.kasper.regionblockacl.config.LangManager;
import com.kasper.regionblockacl.config.PluginConfig;
import com.kasper.regionblockacl.platform.ChatInputService;
import com.kasper.regionblockacl.platform.ChatUi;
import com.kasper.regionblockacl.platform.FoliaScheduler;
import com.kasper.regionblockacl.platform.PlatformUi;
import com.kasper.regionblockacl.platform.UiText;
import com.kasper.regionblockacl.platform.VersionCompat;
import com.sk89q.worldguard.protection.regions.ProtectedRegion;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;

/**
 * Interactive 54-slot Per-Block Whitelist GUI, Online Player Quick-Add picker, chat input prompt,
 * and {@code /rgblock trust} subcommand controller.
 */
public final class WhitelistGuiManager implements Listener {

    private static final int[] INNER_SLOTS = {
            10, 11, 12, 13, 14, 15, 16,
            19, 20, 21, 22, 23, 24, 25,
            28, 29, 30, 31, 32, 33, 34,
            37, 38, 39, 40, 41, 42, 43
    };

    private static final Method PAPER_GET_OFFLINE_CACHED = findPaperOfflineCachedMethod();

    private record PendingTrustContext(BlockCoord coord, String regionId) {
    }

    private final RegionBlockAclPlugin plugin;
    private final RegionBlockAccessManager manager;
    private final Map<UUID, PendingTrustContext> activePrompts = new ConcurrentHashMap<>();

    public WhitelistGuiManager(RegionBlockAclPlugin plugin, RegionBlockAccessManager manager) {
        this.plugin = plugin;
        this.manager = manager;
    }

    public void shutdown() {
        for (UUID uid : new ArrayList<>(activePrompts.keySet())) {
            plugin.getChatInputService().cancelInput(uid);
        }
        activePrompts.clear();
    }

    public boolean hasActivePrompt(UUID playerId) {
        return playerId != null && activePrompts.containsKey(playerId)
                && plugin.getChatInputService().hasPendingInput(playerId);
    }

    public void cancelPrompt(Player player, boolean reopenGui) {
        if (player == null) {
            return;
        }
        UUID uid = player.getUniqueId();
        PendingTrustContext ctx = activePrompts.remove(uid);
        plugin.getChatInputService().cancelInput(uid);
        LangManager lang = plugin.getLangManager();
        plugin.getPlatformUi().sendMessage(player, ChatUi.text(lang.raw("block.gui.whitelist.prompt-cancelled"), ChatUi.MUTED));
        VersionCompat.playSound(player, "minecraft:ui.button.click", 0.7f, 0.9f);
        if (reopenGui && ctx != null) {
            openWhitelistGui(player, ctx.coord(), ctx.regionId(), 0);
        }
    }

    // ==================== /rgblock trust ====================

    public void handleTrustCommand(Player player, String[] args) {
        LangManager lang = plugin.getLangManager();
        PlatformUi ui = plugin.getPlatformUi();

        if (args.length >= 2 && ("cancel".equalsIgnoreCase(args[1]) || "отмена".equalsIgnoreCase(args[1]))) {
            cancelPrompt(player, true);
            return;
        }

        if (args.length < 2) {
            ui.sendMessage(player, ChatUi.text(lang.raw("block.gui.whitelist.usage"), ChatUi.GOLD));
            return;
        }

        String action = args[1].toLowerCase(Locale.ROOT);
        if (!"add".equals(action) && !"remove".equals(action) && !"list".equals(action)) {
            ui.sendMessage(player, ChatUi.text(lang.raw("block.gui.whitelist.usage"), ChatUi.GOLD));
            return;
        }

        Block target = player.getTargetBlockExact(6);
        if (target == null || target.getType().isAir()) {
            ui.sendMessage(player, ChatUi.text(lang.raw("block.gui.whitelist.look-at-block"), ChatUi.CORAL));
            return;
        }
        if (manager.isShopArea(target)) {
            ui.sendMessage(player, ChatUi.text(lang.raw("block.shop-protected"), ChatUi.CORAL));
            return;
        }
        if (!manager.isConfigurableBlock(target)) {
            ui.sendMessage(player, ChatUi.text(lang.raw("block.not-configurable"), ChatUi.CORAL));
            return;
        }
        ProtectedRegion region = manager.findEditableRegionAt(player, target.getLocation());
        if (region == null) {
            ui.sendMessage(player, ChatUi.text(lang.raw("block.stand-in-region-trust"), ChatUi.CORAL));
            return;
        }

        Block canon = manager.canonicalize(target);
        if (canon == null) {
            return;
        }
        String regionId = region.getId().toLowerCase(Locale.ROOT);
        if (!manager.isInsideRegion(canon.getWorld(), regionId, canon)) {
            ui.sendMessage(player, ChatUi.text(lang.raw("block.double-block-outside-region"), ChatUi.CORAL));
            return;
        }
        BlockCoord coord = BukkitBlockCanonicalizer.toCoord(canon);

        if ("list".equals(action)) {
            BlockRule rule = manager.lookupValidRule(canon);
            if (rule == null || rule.trustedPlayers().isEmpty()) {
                ui.sendMessage(player, ChatUi.text(lang.raw("block.gui.whitelist.list-empty"), ChatUi.SAND));
                return;
            }
            ui.sendMessage(player, ChatUi.header(
                    lang.raw("block.gui.whitelist.list-header", "coords", coord.coordsLabel()),
                    ChatUi.translatableBlock(canon.getType(), ChatUi.WHITE)
            ));
            for (UUID trustedId : rule.trustedPlayers()) {
                String name = resolvePlayerName(trustedId, lang.raw("common.unknown"));
                ui.sendMessage(player, ChatUi.railText(name, ChatUi.PURPLE));
            }
            return;
        }

        if (args.length < 3) {
            ui.sendMessage(player, ChatUi.text(lang.raw("block.gui.whitelist.usage"), ChatUi.GOLD));
            return;
        }

        String targetName = args[2].trim();
        if ("add".equals(action)) {
            addByName(player, canon, regionId, targetName);
        } else {
            removeByName(player, canon, regionId, targetName);
        }
    }

    // ==================== 54-Slot Whitelist GUI ====================

    public void openWhitelistGui(Player player, BlockCoord coord, String regionId, int requestedPage) {
        World world = Bukkit.getWorld(coord.world());
        if (world == null) {
            return;
        }
        Block block = world.getBlockAt(coord.x(), coord.y(), coord.z());
        Block canon = manager.canonicalize(block);
        Block effectiveBlock = canon != null ? canon : block;
        BlockCoord effectiveCoord = BukkitBlockCanonicalizer.toCoord(effectiveBlock);
        Material mat = effectiveBlock.getType();
        BlockRule rule = manager.lookupValidRule(effectiveBlock);

        List<UUID> trustedList = rule != null ? new ArrayList<>(rule.trustedPlayers()) : List.of();
        int perPage = INNER_SLOTS.length;
        int maxPage = Math.max(0, (trustedList.size() - 1) / perPage);
        int page = Math.max(0, Math.min(requestedPage, maxPage));

        LangManager lang = plugin.getLangManager();
        PlatformUi ui = plugin.getPlatformUi();
        PluginConfig cfg = plugin.getPluginConfig();

        WhitelistHolder holder = new WhitelistHolder(effectiveCoord, regionId, page, trustedList);
        UiText title = ChatUi.guiTitle(
                ChatUi.text(lang.raw("block.gui.whitelist.title") + " · ", ChatUi.GUI_TITLE)
                        .append(ChatUi.translatableBlock(mat, ChatUi.GOLD))
        );
        Inventory inv = ui.createInventory(holder, 54, title);
        ui.fillBordered54(inv, Material.ORANGE_STAINED_GLASS_PANE, Material.GRAY_STAINED_GLASS_PANE);

        inv.setItem(4, ui.createButton(
                VersionCompat.matchMaterialSafe(mat.name(), Material.CHEST),
                ChatUi.text(lang.raw("block.gui.whitelist.header-title"), ChatUi.GOLD),
                List.of(
                        ChatUi.loreRail(lang.raw("block.gui.list.region-label"), regionId, ChatUi.WHITE),
                        ChatUi.loreRail(lang.raw("block.gui.list.coords-label"), effectiveCoord.coordsLabel(), ChatUi.WHITE),
                        ChatUi.loreRail(
                                lang.raw("block.gui.whitelist.count-label"),
                                trustedList.size() + " / " + cfg.getMaxWhitelistPerBlock(),
                                ChatUi.PURPLE
                        )
                ),
                rule != null && rule.mode() == AccessMode.WHITELIST
        ));

        int start = page * perPage;
        String unknownName = lang.raw("common.unknown");
        String lmb = lang.raw("common.left-click");
        String removeAction = lang.raw("block.gui.whitelist.remove-action");

        for (int idx = 0; idx < perPage; idx++) {
            int dataIdx = start + idx;
            if (dataIdx >= trustedList.size()) {
                break;
            }
            UUID trustedId = trustedList.get(dataIdx);
            String playerName = resolvePlayerName(trustedId, unknownName);
            ItemStack skull = createSafeSkull(trustedId);
            ui.applyItemMeta(
                    skull,
                    ChatUi.text(playerName, ChatUi.PURPLE),
                    List.of(
                            ChatUi.empty(),
                            ChatUi.loreDangerAction(lmb, removeAction)
                    ),
                    false
            );
            inv.setItem(INNER_SLOTS[idx], skull);
        }

        if (trustedList.isEmpty()) {
            List<UiText> emptyLore = new ArrayList<>();
            for (String line : lang.rawList("block.gui.whitelist.empty-lore")) {
                emptyLore.add(ChatUi.text(line, ChatUi.SAND));
            }
            inv.setItem(22, ui.createButton(
                    Material.LIGHT_GRAY_STAINED_GLASS_PANE,
                    ChatUi.text(lang.raw("block.gui.whitelist.empty-title"), ChatUi.MUTED),
                    emptyLore,
                    false
            ));
        }

        inv.setItem(45, ui.createButton(
                Material.ARROW,
                ChatUi.text(lang.raw("common.back"), ChatUi.GOLD),
                List.of(ChatUi.loreAction(lmb, lang.raw("block.gui.whitelist.back-to-block"))),
                false
        ));

        if (page > 0) {
            inv.setItem(46, ui.createButton(
                    Material.ARROW,
                    ChatUi.text(lang.raw("common.previous-page", "page", String.valueOf(page)), ChatUi.GOLD),
                    List.of(ChatUi.loreAction(lmb, lang.raw("common.previous-page", "page", String.valueOf(page)))),
                    false
            ));
        }

        inv.setItem(47, ui.createButton(
                Material.NAME_TAG,
                ChatUi.text(lang.raw("block.gui.whitelist.add-btn-title"), ChatUi.MINT),
                List.of(ChatUi.loreAction(lmb, lang.raw("block.gui.whitelist.add-btn-desc"))),
                false
        ));

        inv.setItem(49, ui.createButton(
                Material.BARRIER,
                ChatUi.text(lang.raw("common.close"), ChatUi.CORAL),
                List.of(ChatUi.loreAction(lmb, lang.raw("common.close"))),
                false
        ));

        inv.setItem(51, ui.createButton(
                Material.COMPASS,
                ChatUi.text(lang.raw("block.gui.whitelist.online-btn-title"), ChatUi.CYAN),
                List.of(ChatUi.loreSecondaryAction(lmb, lang.raw("block.gui.whitelist.online-btn-desc"))),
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

        player.openInventory(inv);
    }

    // ==================== 54-Slot Online Picker GUI ====================

    private void openOnlinePickerGui(Player player, BlockCoord coord, String regionId, int requestedPage) {
        World world = Bukkit.getWorld(coord.world());
        if (world == null) {
            return;
        }
        Block block = world.getBlockAt(coord.x(), coord.y(), coord.z());
        BlockRule rule = manager.lookupValidRule(block);

        List<Player> candidates = new ArrayList<>();
        for (Player online : Bukkit.getOnlinePlayers()) {
            if (online.getUniqueId().equals(player.getUniqueId())) {
                continue;
            }
            if (!player.canSee(online)) {
                continue;
            }
            if (rule != null && rule.isTrusted(online.getUniqueId())) {
                continue;
            }
            candidates.add(online);
        }
        candidates.sort(Comparator.comparing(Player::getName, String.CASE_INSENSITIVE_ORDER));

        List<UUID> candidateIds = new ArrayList<>(candidates.size());
        for (Player p : candidates) {
            candidateIds.add(p.getUniqueId());
        }

        int perPage = INNER_SLOTS.length;
        int maxPage = Math.max(0, (candidateIds.size() - 1) / perPage);
        int page = Math.max(0, Math.min(requestedPage, maxPage));

        LangManager lang = plugin.getLangManager();
        PlatformUi ui = plugin.getPlatformUi();
        String lmb = lang.raw("common.left-click");

        OnlinePickerHolder holder = new OnlinePickerHolder(coord, regionId, page, candidateIds);
        Inventory inv = ui.createInventory(holder, 54, ChatUi.guiTitle(lang.raw("block.gui.whitelist.online-title")));
        ui.fillBordered54(inv, Material.ORANGE_STAINED_GLASS_PANE, Material.GRAY_STAINED_GLASS_PANE);

        int start = page * perPage;
        String addAction = lang.raw("block.gui.whitelist.online-add-action");
        String unknown = lang.raw("common.unknown");

        for (int idx = 0; idx < perPage; idx++) {
            int dataIdx = start + idx;
            if (dataIdx >= candidateIds.size()) {
                break;
            }
            UUID targetId = candidateIds.get(dataIdx);
            String name = resolvePlayerName(targetId, unknown);
            ItemStack skull = createSafeSkull(targetId);
            ui.applyItemMeta(
                    skull,
                    ChatUi.text(name, ChatUi.MINT),
                    List.of(
                            ChatUi.empty(),
                            ChatUi.loreAction(lmb, addAction)
                    ),
                    false
            );
            inv.setItem(INNER_SLOTS[idx], skull);
        }

        if (candidateIds.isEmpty()) {
            inv.setItem(22, ui.createButton(
                    Material.LIGHT_GRAY_STAINED_GLASS_PANE,
                    ChatUi.text(lang.raw("block.gui.whitelist.empty-title"), ChatUi.MUTED),
                    List.of(),
                    false
            ));
        }

        inv.setItem(45, ui.createButton(
                Material.ARROW,
                ChatUi.text(lang.raw("common.back"), ChatUi.GOLD),
                List.of(ChatUi.loreAction(lmb, lang.raw("block.gui.whitelist.header-title"))),
                false
        ));
        if (page > 0) {
            inv.setItem(46, ui.createButton(
                    Material.ARROW,
                    ChatUi.text(lang.raw("common.previous-page", "page", String.valueOf(page)), ChatUi.GOLD),
                    List.of(),
                    false
            ));
        }
        inv.setItem(49, ui.createButton(
                Material.BARRIER,
                ChatUi.text(lang.raw("common.close"), ChatUi.CORAL),
                List.of(ChatUi.loreAction(lmb, lang.raw("common.close"))),
                false
        ));
        if (page < maxPage) {
            inv.setItem(52, ui.createButton(
                    Material.ARROW,
                    ChatUi.text(lang.raw("common.next-page", "page", String.valueOf(page + 2)), ChatUi.GOLD),
                    List.of(),
                    false
            ));
        }

        player.openInventory(inv);
    }

    // ==================== Chat Add-by-Name Prompt ====================

    private void startAddPrompt(Player player, BlockCoord coord, String regionId) {
        LangManager lang = plugin.getLangManager();
        PlatformUi ui = plugin.getPlatformUi();
        int timeoutSeconds = plugin.getPluginConfig().getChatInputTimeoutSeconds();
        UUID uid = player.getUniqueId();

        activePrompts.put(uid, new PendingTrustContext(coord, regionId));
        player.closeInventory();

        ui.sendMessage(player, ChatUi.header(lang.raw("block.gui.whitelist.prompt-title"), regionId));
        ui.sendMessage(player, ChatUi.railText(
                lang.raw("block.gui.whitelist.prompt-body", "seconds", String.valueOf(timeoutSeconds)),
                ChatUi.SAND
        ));
        ui.sendMessage(player, ChatUi.actions(
                ChatUi.pillRun(
                        lang.raw("block.gui.whitelist.prompt-cancel-btn"),
                        ChatUi.CORAL,
                        "/rgblock trust cancel",
                        lang.raw("block.gui.whitelist.prompt-cancel-hover")
                )
        ));

        ChatInputService chatInput = plugin.getChatInputService();
        chatInput.awaitInput(
                player,
                timeoutSeconds * 1000L,
                rawInput -> {
                    activePrompts.remove(uid);
                    String trimmed = rawInput == null ? "" : rawInput.trim();
                    if (trimmed.isEmpty() || "cancel".equalsIgnoreCase(trimmed) || "отмена".equalsIgnoreCase(trimmed)) {
                        ui.sendMessage(player, ChatUi.text(lang.raw("block.gui.whitelist.prompt-cancelled"), ChatUi.MUTED));
                        openWhitelistGui(player, coord, regionId, 0);
                        return;
                    }
                    World world = Bukkit.getWorld(coord.world());
                    if (world == null || !manager.canManageRegion(player, world, regionId)) {
                        ui.sendMessage(player, ChatUi.text(lang.raw("block.owner-lost", "region", regionId), ChatUi.CORAL));
                        return;
                    }
                    Block block = world.getBlockAt(coord.x(), coord.y(), coord.z());
                    Block canon = manager.canonicalize(block);
                    addByName(player, canon != null ? canon : block, regionId, trimmed);
                    openWhitelistGui(player, coord, regionId, 0);
                },
                () -> {
                    activePrompts.remove(uid);
                    ui.sendMessage(player, ChatUi.text(lang.raw("block.gui.whitelist.prompt-cancelled"), ChatUi.MUTED));
                }
        );
    }

    // ==================== Inventory Listeners ====================

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) {
            return;
        }
        InventoryHolder holder = event.getInventory().getHolder();
        if (holder instanceof WhitelistHolder wlHolder) {
            event.setCancelled(true);
            handleWhitelistClick(player, wlHolder, event.getRawSlot());
        } else if (holder instanceof OnlinePickerHolder onlineHolder) {
            event.setCancelled(true);
            handleOnlinePickerClick(player, onlineHolder, event.getRawSlot());
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onInventoryDrag(InventoryDragEvent event) {
        InventoryHolder holder = event.getInventory().getHolder();
        if (holder instanceof WhitelistHolder || holder instanceof OnlinePickerHolder) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        activePrompts.remove(event.getPlayer().getUniqueId());
    }

    @EventHandler
    public void onWorldChange(PlayerChangedWorldEvent event) {
        activePrompts.remove(event.getPlayer().getUniqueId());
    }

    private void handleWhitelistClick(Player player, WhitelistHolder holder, int slot) {
        if (slot < 0 || slot >= 54) {
            return;
        }
        FoliaScheduler scheduler = plugin.getScheduler();
        if (slot == 49) {
            scheduler.runForPlayer(player, player::closeInventory);
            return;
        }
        World world = Bukkit.getWorld(holder.coord().world());
        if (world == null || !manager.canUseRgblockInContext(player, true) || !manager.canManageRegion(player, world, holder.regionId())) {
            if (world != null && !manager.canManageRegion(player, world, holder.regionId())) {
                plugin.getPlatformUi().sendMessage(player, ChatUi.text(
                        plugin.getLangManager().raw("block.owner-lost", "region", holder.regionId()),
                        ChatUi.CORAL
                ));
            }
            scheduler.runForPlayer(player, player::closeInventory);
            return;
        }

        if (slot == 45) {
            Block block = world.getBlockAt(holder.coord().x(), holder.coord().y(), holder.coord().z());
            scheduler.runForPlayer(player, () -> manager.openBlockEditGui(player, block, holder.regionId()));
            return;
        }
        if (slot == 46 && holder.page() > 0) {
            scheduler.runForPlayer(player, () -> openWhitelistGui(player, holder.coord(), holder.regionId(), holder.page() - 1));
            return;
        }
        if (slot == 47) {
            scheduler.runForPlayer(player, () -> startAddPrompt(player, holder.coord(), holder.regionId()));
            return;
        }
        if (slot == 51) {
            scheduler.runForPlayer(player, () -> openOnlinePickerGui(player, holder.coord(), holder.regionId(), 0));
            return;
        }
        if (slot == 52) {
            int maxPage = Math.max(0, (holder.trustedIds().size() - 1) / INNER_SLOTS.length);
            if (holder.page() < maxPage) {
                scheduler.runForPlayer(player, () -> openWhitelistGui(player, holder.coord(), holder.regionId(), holder.page() + 1));
            }
            return;
        }

        int idx = indexOfInnerSlot(slot);
        if (idx < 0) {
            return;
        }
        int dataIdx = holder.page() * INNER_SLOTS.length + idx;
        if (dataIdx >= holder.trustedIds().size()) {
            return;
        }
        UUID targetId = holder.trustedIds().get(dataIdx);
        Block block = world.getBlockAt(holder.coord().x(), holder.coord().y(), holder.coord().z());
        scheduler.runForPlayer(player, () -> {
            removeTrustedUuid(player, block, holder.regionId(), targetId);
            openWhitelistGui(player, holder.coord(), holder.regionId(), holder.page());
        });
    }

    private void handleOnlinePickerClick(Player player, OnlinePickerHolder holder, int slot) {
        if (slot < 0 || slot >= 54) {
            return;
        }
        FoliaScheduler scheduler = plugin.getScheduler();
        if (slot == 49) {
            scheduler.runForPlayer(player, player::closeInventory);
            return;
        }
        World world = Bukkit.getWorld(holder.coord().world());
        if (world == null || !manager.canUseRgblockInContext(player, true) || !manager.canManageRegion(player, world, holder.regionId())) {
            scheduler.runForPlayer(player, player::closeInventory);
            return;
        }
        if (slot == 45) {
            scheduler.runForPlayer(player, () -> openWhitelistGui(player, holder.coord(), holder.regionId(), 0));
            return;
        }
        if (slot == 46 && holder.page() > 0) {
            scheduler.runForPlayer(player, () -> openOnlinePickerGui(player, holder.coord(), holder.regionId(), holder.page() - 1));
            return;
        }
        if (slot == 52) {
            int maxPage = Math.max(0, (holder.candidateIds().size() - 1) / INNER_SLOTS.length);
            if (holder.page() < maxPage) {
                scheduler.runForPlayer(player, () -> openOnlinePickerGui(player, holder.coord(), holder.regionId(), holder.page() + 1));
            }
            return;
        }

        int idx = indexOfInnerSlot(slot);
        if (idx < 0) {
            return;
        }
        int dataIdx = holder.page() * INNER_SLOTS.length + idx;
        if (dataIdx >= holder.candidateIds().size()) {
            return;
        }
        UUID targetId = holder.candidateIds().get(dataIdx);
        String targetName = resolvePlayerName(targetId, plugin.getLangManager().raw("common.unknown"));
        Block block = world.getBlockAt(holder.coord().x(), holder.coord().y(), holder.coord().z());
        scheduler.runForPlayer(player, () -> {
            addTrustedUuid(player, block, holder.regionId(), targetId, targetName);
            openWhitelistGui(player, holder.coord(), holder.regionId(), 0);
        });
    }

    // ==================== Mutation Helpers ====================

    private void addByName(Player actor, Block canon, String regionId, String targetName) {
        LangManager lang = plugin.getLangManager();
        PlatformUi ui = plugin.getPlatformUi();
        OfflinePlayer resolved = findKnownPlayer(targetName);
        if (resolved == null || resolved.getUniqueId() == null) {
            ui.sendMessage(actor, ChatUi.text(lang.raw("block.gui.whitelist.player-not-found", "player", targetName), ChatUi.CORAL));
            VersionCompat.playSound(actor, "minecraft:entity.villager.no", 0.7f, 1.0f);
            return;
        }
        String displayName = resolved.getName() != null ? resolved.getName() : targetName;
        addTrustedUuid(actor, canon, regionId, resolved.getUniqueId(), displayName);
    }

    private void addTrustedUuid(Player actor, Block canon, String regionId, UUID targetId, String displayName) {
        LangManager lang = plugin.getLangManager();
        PlatformUi ui = plugin.getPlatformUi();

        if (targetId.equals(actor.getUniqueId())) {
            ui.sendMessage(actor, ChatUi.text(lang.raw("block.gui.whitelist.cannot-add-self"), ChatUi.CORAL));
            VersionCompat.playSound(actor, "minecraft:entity.villager.no", 0.7f, 1.0f);
            return;
        }
        BlockRule existing = manager.lookupValidRule(canon);
        if (existing != null && existing.isTrusted(targetId)) {
            ui.sendMessage(actor, ChatUi.text(lang.raw("block.gui.whitelist.already-trusted", "player", displayName), ChatUi.CORAL));
            VersionCompat.playSound(actor, "minecraft:entity.villager.no", 0.7f, 1.0f);
            return;
        }
        int maxWhitelist = plugin.getPluginConfig().getMaxWhitelistPerBlock();
        int currentCount = existing != null ? existing.trustedPlayers().size() : 0;
        if (currentCount >= maxWhitelist) {
            ui.sendMessage(actor, ChatUi.text(lang.raw(
                    "block.gui.whitelist.limit-reached",
                    "count", String.valueOf(currentCount),
                    "limit", String.valueOf(maxWhitelist)
            ), ChatUi.CORAL));
            VersionCompat.playSound(actor, "minecraft:entity.villager.no", 0.7f, 1.0f);
            return;
        }

        if (manager.addTrustedPlayer(actor, canon, regionId, targetId)) {
            ui.sendMessage(actor, ChatUi.text(lang.raw("block.gui.whitelist.added", "player", displayName), ChatUi.MINT));
            VersionCompat.playSound(actor, "minecraft:block.note_block.pling", 0.75f, 1.35f);
        }
    }

    private void removeByName(Player actor, Block canon, String regionId, String targetName) {
        LangManager lang = plugin.getLangManager();
        PlatformUi ui = plugin.getPlatformUi();
        BlockRule existing = manager.lookupValidRule(canon);
        if (existing == null || existing.trustedPlayers().isEmpty()) {
            ui.sendMessage(actor, ChatUi.text(lang.raw("block.gui.whitelist.not-trusted", "player", targetName), ChatUi.CORAL));
            return;
        }

        UUID matched = null;
        String displayName = targetName;
        OfflinePlayer known = findKnownPlayer(targetName);
        if (known != null && existing.isTrusted(known.getUniqueId())) {
            matched = known.getUniqueId();
            if (known.getName() != null) {
                displayName = known.getName();
            }
        } else {
            for (UUID uid : existing.trustedPlayers()) {
                OfflinePlayer op = Bukkit.getOfflinePlayer(uid);
                if (op.getName() != null && op.getName().equalsIgnoreCase(targetName)) {
                    matched = uid;
                    displayName = op.getName();
                    break;
                }
            }
        }

        if (matched == null) {
            ui.sendMessage(actor, ChatUi.text(lang.raw("block.gui.whitelist.not-trusted", "player", targetName), ChatUi.CORAL));
            VersionCompat.playSound(actor, "minecraft:entity.villager.no", 0.7f, 1.0f);
            return;
        }
        removeTrustedUuid(actor, canon, regionId, matched, displayName);
    }

    private void removeTrustedUuid(Player actor, Block canon, String regionId, UUID targetId) {
        String name = resolvePlayerName(targetId, plugin.getLangManager().raw("common.unknown"));
        removeTrustedUuid(actor, canon, regionId, targetId, name);
    }

    private void removeTrustedUuid(Player actor, Block canon, String regionId, UUID targetId, String displayName) {
        LangManager lang = plugin.getLangManager();
        PlatformUi ui = plugin.getPlatformUi();
        if (manager.removeTrustedPlayer(actor, canon, regionId, targetId)) {
            ui.sendMessage(actor, ChatUi.text(lang.raw("block.gui.whitelist.removed", "player", displayName), ChatUi.GOLD));
            VersionCompat.playSound(actor, "minecraft:ui.button.click", 0.7f, 0.9f);
        } else {
            ui.sendMessage(actor, ChatUi.text(lang.raw("block.gui.whitelist.not-trusted", "player", displayName), ChatUi.CORAL));
        }
    }

    // ==================== Safe OfflinePlayer & Skull Utilities ====================

    private static OfflinePlayer findKnownPlayer(String name) {
        if (name == null || name.isBlank()) {
            return null;
        }
        Player online = Bukkit.getPlayerExact(name);
        if (online != null) {
            return online;
        }
        if (PAPER_GET_OFFLINE_CACHED != null) {
            try {
                Object cached = PAPER_GET_OFFLINE_CACHED.invoke(null, name);
                if (cached instanceof OfflinePlayer op) {
                    return op;
                }
            } catch (Throwable ignored) {
                // Fall back to local offline player cache scan
            }
        }
        for (OfflinePlayer offline : Bukkit.getOfflinePlayers()) {
            if (offline.getName() != null && offline.getName().equalsIgnoreCase(name)) {
                return offline;
            }
        }
        return null;
    }

    private static String resolvePlayerName(UUID playerId, String unknownFallback) {
        if (playerId == null) {
            return unknownFallback;
        }
        Player online = Bukkit.getPlayer(playerId);
        if (online != null) {
            return online.getName();
        }
        OfflinePlayer offline = Bukkit.getOfflinePlayer(playerId);
        if (offline.getName() != null && !offline.getName().isBlank()) {
            return offline.getName();
        }
        return unknownFallback + " (" + playerId.toString().substring(0, 8) + ")";
    }

    private static ItemStack createSafeSkull(UUID playerId) {
        ItemStack stack = new ItemStack(Material.PLAYER_HEAD);
        if (playerId != null && stack.getItemMeta() instanceof SkullMeta skullMeta) {
            try {
                OfflinePlayer offline = Bukkit.getOfflinePlayer(playerId);
                skullMeta.setOwningPlayer(offline);
                stack.setItemMeta(skullMeta);
            } catch (Throwable ignored) {
                // Keep plain player head if profile lookup is unavailable
            }
        }
        return stack;
    }

    private static int indexOfInnerSlot(int rawSlot) {
        for (int i = 0; i < INNER_SLOTS.length; i++) {
            if (INNER_SLOTS[i] == rawSlot) {
                return i;
            }
        }
        return -1;
    }

    private static Method findPaperOfflineCachedMethod() {
        try {
            return Bukkit.class.getMethod("getOfflinePlayerIfCached", String.class);
        } catch (NoSuchMethodException ignored) {
            return null;
        }
    }

    private record WhitelistHolder(BlockCoord coord, String regionId, int page, List<UUID> trustedIds)
            implements InventoryHolder {
        @Override
        public Inventory getInventory() {
            return null;
        }
    }

    private record OnlinePickerHolder(BlockCoord coord, String regionId, int page, List<UUID> candidateIds)
            implements InventoryHolder {
        @Override
        public Inventory getInventory() {
            return null;
        }
    }
}
