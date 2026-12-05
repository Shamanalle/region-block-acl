package com.kasper.regionblockacl.flags;

import com.kasper.regionblockacl.RegionBlockAclPlugin;
import com.kasper.regionblockacl.platform.ChatUi;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

/**
 * Handles {@code /rgflags [region|cancel]} command execution and tab completion.
 */
public final class RgFlagsCommand implements CommandExecutor, TabCompleter {

    private final RegionBlockAclPlugin plugin;
    private final RegionFlagsMenuManager manager;

    public RgFlagsCommand(RegionBlockAclPlugin plugin, RegionFlagsMenuManager manager) {
        this.plugin = plugin;
        this.manager = manager;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            plugin.getPlatformUi().sendMessage(
                    sender,
                    ChatUi.text(plugin.getLangManager().raw("common.players-only"), ChatUi.CORAL)
            );
            return true;
        }
        if (!hasUsePermission(player)) {
            plugin.getPlatformUi().sendMessage(
                    player,
                    ChatUi.text(plugin.getLangManager().raw("common.no-permission"), ChatUi.CORAL)
            );
            return true;
        }
        String arg = args.length > 0 ? args[0] : null;
        manager.openMenu(player, arg);
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (!(sender instanceof Player player) || !hasUsePermission(player)) {
            return List.of();
        }
        if (args.length != 1) {
            return List.of();
        }
        String prefix = args[0].toLowerCase(Locale.ROOT);
        List<String> suggestions = new ArrayList<>();
        for (String regionName : manager.getOwnedRegionNames(player)) {
            if (regionName.toLowerCase(Locale.ROOT).startsWith(prefix)) {
                suggestions.add(regionName);
            }
        }
        if ("cancel".startsWith(prefix) && !suggestions.contains("cancel")) {
            suggestions.add("cancel");
        }
        return suggestions;
    }

    private static boolean hasUsePermission(Player player) {
        return player.isOp()
                || player.hasPermission("regionblockacl.flags")
                || player.hasPermission("regionblockacl.admin")
                || player.hasPermission("regionblockacl.bypass");
    }
}
