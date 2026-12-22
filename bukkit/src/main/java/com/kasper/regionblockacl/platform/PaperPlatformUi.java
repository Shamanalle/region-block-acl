package com.kasper.regionblockacl.platform;

import java.util.ArrayList;
import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

/**
 * Native Paper / Purpur / Folia Adventure implementation of {@link PlatformUi}.
 */
public final class PaperPlatformUi implements PlatformUi {

    @Override
    public void sendMessage(CommandSender sender, UiText text) {
        if (sender == null || text == null) {
            return;
        }
        sender.sendMessage(toComponent(text, false));
    }

    @Override
    public void sendActionBar(Player player, UiText text) {
        if (player == null || text == null) {
            return;
        }
        player.sendActionBar(toComponent(text, false));
    }

    @Override
    public Inventory createInventory(InventoryHolder holder, int size, UiText title) {
        Component titleComp = title != null ? toComponent(title, true) : Component.empty();
        return Bukkit.createInventory(holder, size, titleComp);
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
                meta.displayName(toComponent(name, true));
            }
            if (lore != null && !lore.isEmpty()) {
                List<Component> lines = new ArrayList<>(lore.size());
                for (UiText line : lore) {
                    lines.add(line == null ? Component.empty() : toComponent(line, true));
                }
                meta.lore(lines);
            }
            if (glint) {
                VersionCompat.applyGlint(meta);
            }
            VersionCompat.applyHideItemFlags(meta);
            stack.setItemMeta(meta);
        }
        VersionCompat.hideProfileTooltip(stack);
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
            meta.displayName(Component.text(" ").decoration(TextDecoration.ITALIC, TextDecoration.State.FALSE));
            VersionCompat.applyHideTooltip(meta);
            VersionCompat.applyHideItemFlags(meta);
            pane.setItemMeta(meta);
        }
        return pane;
    }

    public static Component toComponent(UiText node, boolean stripDefaultItalic) {
        if (node == null) {
            return Component.empty();
        }
        Component comp;
        if (node.isTranslatable()) {
            String fallback = node.translationFallback();
            comp = (fallback != null && !fallback.isEmpty())
                    ? Component.translatable(node.translationKey(), fallback)
                    : Component.translatable(node.translationKey());
        } else {
            comp = Component.text(node.text() == null ? "" : node.text());
        }

        if (node.hexColor() != null && !node.hexColor().isEmpty()) {
            TextColor color = TextColor.fromHexString(node.hexColor());
            if (color != null) {
                comp = comp.color(color);
            }
        }
        if (node.bold() != null) {
            comp = comp.decoration(TextDecoration.BOLD, node.bold() ? TextDecoration.State.TRUE : TextDecoration.State.FALSE);
        }
        if (node.italic() != null) {
            comp = comp.decoration(TextDecoration.ITALIC, node.italic() ? TextDecoration.State.TRUE : TextDecoration.State.FALSE);
        } else if (stripDefaultItalic) {
            comp = comp.decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE);
        }

        if (node.clickAction() != null && node.clickValue() != null) {
            ClickEvent click = switch (node.clickAction()) {
                case RUN_COMMAND -> ClickEvent.runCommand(node.clickValue());
                case SUGGEST_COMMAND -> ClickEvent.suggestCommand(node.clickValue());
                case OPEN_URL -> ClickEvent.openUrl(node.clickValue());
                case COPY_TO_CLIPBOARD -> ClickEvent.copyToClipboard(node.clickValue());
            };
            comp = comp.clickEvent(click);
        }
        if (node.hoverText() != null) {
            comp = comp.hoverEvent(HoverEvent.showText(toComponent(node.hoverText(), false)));
        }
        for (UiText child : node.children()) {
            comp = comp.append(toComponent(child, stripDefaultItalic));
        }
        return comp;
    }
}
