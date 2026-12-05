package com.kasper.regionblockacl.platform;

import java.util.ArrayList;
import java.util.List;
import net.md_5.bungee.api.ChatColor;
import net.md_5.bungee.api.ChatMessageType;
import net.md_5.bungee.api.chat.BaseComponent;
import net.md_5.bungee.api.chat.ClickEvent;
import net.md_5.bungee.api.chat.HoverEvent;
import net.md_5.bungee.api.chat.TextComponent;
import net.md_5.bungee.api.chat.TranslatableComponent;
import net.md_5.bungee.api.chat.hover.content.Text;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

/**
 * Pure Spigot / BungeeChat fallback implementation of {@link PlatformUi} with zero Paper-only dependencies.
 */
@SuppressWarnings("deprecation")
public final class SpigotPlatformUi implements PlatformUi {

    @Override
    public void sendMessage(CommandSender sender, UiText text) {
        if (sender == null || text == null) {
            return;
        }
        if (sender instanceof Player player) {
            player.spigot().sendMessage(toBungeeComponent(text));
        } else {
            sender.sendMessage(toLegacyString(text, false));
        }
    }

    @Override
    public void sendActionBar(Player player, UiText text) {
        if (player == null || text == null) {
            return;
        }
        player.spigot().sendMessage(ChatMessageType.ACTION_BAR, toBungeeComponent(text));
    }

    @Override
    public Inventory createInventory(InventoryHolder holder, int size, UiText title) {
        String legacyTitle = title != null ? toLegacyString(title, true) : "";
        return Bukkit.createInventory(holder, size, legacyTitle);
    }

    @Override
    public ItemStack createButton(Material material, UiText name, List<UiText> lore, boolean glint) {
        Material safeMat = (material != null && !material.isAir() && material.isItem()) ? material : Material.STONE;
        return applyItemMeta(new ItemStack(safeMat), name, lore, glint);
    }

    @Override
    public ItemStack applyItemMeta(ItemStack stack, UiText name, List<UiText> lore, boolean glint) {
        if (stack == null) {
            return new ItemStack(Material.STONE);
        }
        ItemMeta meta = stack.getItemMeta();
        if (meta != null) {
            if (name != null) {
                meta.setDisplayName(toLegacyString(name, true));
            }
            if (lore != null && !lore.isEmpty()) {
                List<String> lines = new ArrayList<>(lore.size());
                for (UiText line : lore) {
                    lines.add(line == null ? "" : toLegacyString(line, true));
                }
                meta.setLore(lines);
            }
            if (glint) {
                VersionCompat.applyGlint(meta);
            }
            VersionCompat.applyHideItemFlags(meta);
            stack.setItemMeta(meta);
        }
        return stack;
    }

    @Override
    public ItemStack createBlankPane(Material material) {
        Material safeMat = (material != null && !material.isAir() && material.isItem())
                ? material
                : Material.GRAY_STAINED_GLASS_PANE;
        ItemStack pane = new ItemStack(safeMat);
        ItemMeta meta = pane.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(ChatColor.RESET + " ");
            VersionCompat.applyHideTooltip(meta);
            VersionCompat.applyHideItemFlags(meta);
            pane.setItemMeta(meta);
        }
        return pane;
    }

    private static BaseComponent toBungeeComponent(UiText node) {
        if (node == null) {
            return new TextComponent("");
        }
        BaseComponent comp = node.isTranslatable()
                ? new TranslatableComponent(node.translationKey())
                : new TextComponent(node.text() == null ? "" : node.text());

        ChatColor color = parseColor(node.hexColor());
        if (color != null) {
            comp.setColor(color);
        }
        if (node.bold() != null) {
            comp.setBold(node.bold());
        }
        if (node.italic() != null) {
            comp.setItalic(node.italic());
        }
        if (node.clickAction() != null && node.clickValue() != null) {
            ClickEvent.Action action = switch (node.clickAction()) {
                case RUN_COMMAND -> ClickEvent.Action.RUN_COMMAND;
                case SUGGEST_COMMAND -> ClickEvent.Action.SUGGEST_COMMAND;
                case OPEN_URL -> ClickEvent.Action.OPEN_URL;
                case COPY_TO_CLIPBOARD -> ClickEvent.Action.COPY_TO_CLIPBOARD;
            };
            comp.setClickEvent(new ClickEvent(action, node.clickValue()));
        }
        if (node.hoverText() != null) {
            comp.setHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, new Text(new BaseComponent[]{toBungeeComponent(node.hoverText())})));
        }
        for (UiText child : node.children()) {
            comp.addExtra(toBungeeComponent(child));
        }
        return comp;
    }

    private static String toLegacyString(UiText node, boolean nonItalicReset) {
        if (node == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        appendLegacy(sb, node, nonItalicReset);
        return sb.toString();
    }

    private static void appendLegacy(StringBuilder sb, UiText node, boolean nonItalicReset) {
        if (nonItalicReset) {
            sb.append(ChatColor.RESET);
        }
        ChatColor color = parseColor(node.hexColor());
        if (color != null) {
            sb.append(color);
        }
        if (Boolean.TRUE.equals(node.bold())) {
            sb.append(ChatColor.BOLD);
        }
        if (Boolean.TRUE.equals(node.italic())) {
            sb.append(ChatColor.ITALIC);
        }
        if (node.isTranslatable()) {
            String fallback = node.translationFallback();
            sb.append(fallback != null && !fallback.isEmpty() ? fallback : node.translationKey());
        } else if (node.text() != null) {
            sb.append(node.text());
        }
        for (UiText child : node.children()) {
            appendLegacy(sb, child, nonItalicReset);
        }
    }

    private static ChatColor parseColor(String hex) {
        if (hex == null || hex.isBlank()) {
            return null;
        }
        try {
            return ChatColor.of(hex.trim());
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }
}
