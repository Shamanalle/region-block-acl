package com.kasper.regionblockacl.command;

import com.kasper.regionblockacl.RegionBlockAclPlugin;
import com.kasper.regionblockacl.common.limit.PermissionLimitResolver;
import com.kasper.regionblockacl.config.LangManager;
import com.kasper.regionblockacl.platform.ChatUi;
import com.kasper.regionblockacl.platform.PlatformUi;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;

/**
 * Administrative command handler for {@code /regionblockacl <reload|info>}.
 */
public final class AdminCommand implements CommandExecutor, TabCompleter {

    private final RegionBlockAclPlugin plugin;

    public AdminCommand(RegionBlockAclPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        LangManager lang = plugin.getLangManager();
        PlatformUi ui = plugin.getPlatformUi();
        if (!sender.hasPermission(PermissionLimitResolver.PERM_ADMIN)) {
            ui.sendMessage(sender, ChatUi.text(lang.raw("common.no-permission"), ChatUi.CORAL));
            return true;
        }

        String sub = args.length == 0 ? "info" : args[0].toLowerCase(Locale.ROOT);
        if ("reload".equals(sub)) {
            plugin.reloadAll();
            ui.sendMessage(sender, ChatUi.text(plugin.getLangManager().raw("common.reloaded"), ChatUi.MINT));
            return true;
        }

        String version = plugin.getPluginVersionSafe();
        String storageName = plugin.getPluginConfig().getStorageType().name();
        String ruleCount = String.valueOf(plugin.getBlockAccessManager().getRuleCount());
        ui.sendMessage(sender, ChatUi.header(
                "RegionBlockACL",
                lang.raw("common.plugin-info", "version", version, "storage", storageName, "rules", ruleCount)
        ));
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (!sender.hasPermission(PermissionLimitResolver.PERM_ADMIN)) {
            return Collections.emptyList();
        }
        if (args.length == 1) {
            String prefix = args[0].toLowerCase(Locale.ROOT);
            List<String> out = new ArrayList<>();
            for (String sub : List.of("reload", "info")) {
                if (sub.startsWith(prefix)) {
                    out.add(sub);
                }
            }
            return out;
        }
        return Collections.emptyList();
    }
}
