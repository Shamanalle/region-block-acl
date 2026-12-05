package com.kasper.regionblockacl.platform;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.List;
import java.util.Locale;
import org.bukkit.Material;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;

/**
 * Abstraction over Paper Adventure UI APIs and Spigot BungeeChat legacy UI APIs.
 */
public interface PlatformUi {

    static PlatformUi detect() {
        if (VersionCompat.isPaperAdventureAvailable()) {
            return new PaperPlatformUi();
        }
        return new SpigotPlatformUi();
    }

    void sendMessage(CommandSender sender, UiText text);

    void sendActionBar(Player player, UiText text);

    Inventory createInventory(InventoryHolder holder, int size, UiText title);

    ItemStack createButton(Material material, UiText name, List<UiText> lore, boolean glint);

    ItemStack applyItemMeta(ItemStack stack, UiText name, List<UiText> lore, boolean glint);

    ItemStack createBlankPane(Material material);

    default void fillBordered54(Inventory inv, Material border, Material inner) {
        if (inv == null) {
            return;
        }
        ItemStack borderPane = createBlankPane(border != null ? border : Material.ORANGE_STAINED_GLASS_PANE);
        ItemStack innerPane = createBlankPane(inner != null ? inner : Material.GRAY_STAINED_GLASS_PANE);
        int size = inv.getSize();
        for (int i = 0; i < size; i++) {
            inv.setItem(i, borderPane);
        }
        if (size >= 54) {
            for (int i = 10; i <= 43; i++) {
                int col = i % 9;
                if (col >= 1 && col <= 7) {
                    inv.setItem(i, innerPane);
                }
            }
        }
    }

    default String formatNumber(double amount) {
        if (!Double.isFinite(amount)) {
            return "0";
        }
        double rounded = BigDecimal.valueOf(amount).setScale(2, RoundingMode.HALF_UP).doubleValue();
        DecimalFormatSymbols sym = new DecimalFormatSymbols(Locale.US);
        sym.setGroupingSeparator(' ');
        sym.setDecimalSeparator('.');
        if (Math.abs(rounded - Math.rint(rounded)) <= 1e-6) {
            return new DecimalFormat("#,##0", sym).format(Math.round(rounded));
        }
        return new DecimalFormat("#,##0.##", sym).format(rounded);
    }
}
