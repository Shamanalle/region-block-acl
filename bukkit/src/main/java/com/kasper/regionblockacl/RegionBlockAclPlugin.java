package com.kasper.regionblockacl;

import com.kasper.regionblockacl.acl.RegionBlockAccessManager;
import com.kasper.regionblockacl.api.RegionBlockAclAPI;
import com.kasper.regionblockacl.command.AdminCommand;
import com.kasper.regionblockacl.config.LangManager;
import com.kasper.regionblockacl.config.PluginConfig;
import com.kasper.regionblockacl.flags.FlagsGuiConfig;
import com.kasper.regionblockacl.flags.RegionFlagsMenuManager;
import com.kasper.regionblockacl.flags.RgFlagsCommand;
import com.kasper.regionblockacl.integration.ShopCompatibilityService;
import com.kasper.regionblockacl.integration.VaultEconomyHook;
import com.kasper.regionblockacl.platform.ChatInputService;
import com.kasper.regionblockacl.platform.FoliaScheduler;
import com.kasper.regionblockacl.platform.PlatformUi;
import com.kasper.regionblockacl.platform.WorldGuardCompat;
import org.bukkit.Bukkit;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.ServicePriority;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Main Bukkit / Paper / Purpur / Folia plugin entry point for RegionBlockACL.
 */
public final class RegionBlockAclPlugin extends JavaPlugin {

    private PluginConfig pluginConfig;
    private LangManager langManager;
    private FoliaScheduler scheduler;
    private PlatformUi platformUi;
    private ChatInputService chatInputService;
    private ShopCompatibilityService shopCompatibilityService;
    private VaultEconomyHook vaultEconomyHook;
    private FlagsGuiConfig flagsGuiConfig;
    private RegionBlockAccessManager blockAccessManager;
    private RegionFlagsMenuManager flagsMenuManager;

    @Override
    public void onEnable() {
        this.pluginConfig = new PluginConfig(this);
        this.langManager = new LangManager(this);
        this.langManager.reload(pluginConfig.getLanguage());

        this.scheduler = new FoliaScheduler(this);
        this.platformUi = PlatformUi.detect();
        this.chatInputService = new ChatInputService(this, scheduler);
        this.chatInputService.registerListeners();

        this.shopCompatibilityService = new ShopCompatibilityService(pluginConfig);
        this.blockAccessManager = new RegionBlockAccessManager(this, shopCompatibilityService);

        if (!WorldGuardCompat.isAvailable()) {
            getLogger().severe("WorldGuard was not detected! Disabling RegionBlockACL.");
            Bukkit.getPluginManager().disablePlugin(this);
            return;
        }

        this.vaultEconomyHook = new VaultEconomyHook(this);
        this.vaultEconomyHook.init();
        this.flagsGuiConfig = FlagsGuiConfig.load(this);
        this.flagsMenuManager = new RegionFlagsMenuManager(this, flagsGuiConfig, vaultEconomyHook);

        Bukkit.getPluginManager().registerEvents(blockAccessManager, this);
        Bukkit.getPluginManager().registerEvents(blockAccessManager.getWhitelistGuiManager(), this);
        Bukkit.getPluginManager().registerEvents(flagsMenuManager, this);
        blockAccessManager.start();

        Bukkit.getServicesManager().register(
                RegionBlockAclAPI.class,
                blockAccessManager,
                this,
                ServicePriority.Normal
        );

        PluginCommand rgblockCmd = getCommand("rgblock");
        if (rgblockCmd != null) {
            rgblockCmd.setExecutor(blockAccessManager);
            rgblockCmd.setTabCompleter(blockAccessManager);
        }

        PluginCommand rgflagsCmd = getCommand("rgflags");
        if (rgflagsCmd != null) {
            RgFlagsCommand flagsExecutor = new RgFlagsCommand(this, flagsMenuManager);
            rgflagsCmd.setExecutor(flagsExecutor);
            rgflagsCmd.setTabCompleter(flagsExecutor);
        }

        PluginCommand adminCmd = getCommand("regionblockacl");
        if (adminCmd != null) {
            AdminCommand adminExecutor = new AdminCommand(this);
            adminCmd.setExecutor(adminExecutor);
            adminCmd.setTabCompleter(adminExecutor);
        }

        getLogger().info("RegionBlockACL v" + getPluginVersionSafe()
                + " enabled (Folia=" + scheduler.isFolia()
                + ", UI=" + platformUi.getClass().getSimpleName()
                + ", Storage=" + pluginConfig.getStorageType()
                + ", Vault=" + vaultEconomyHook.isAvailable() + ").");
    }

    @Override
    public void onDisable() {
        Bukkit.getServicesManager().unregisterAll(this);

        if (flagsMenuManager != null) {
            flagsMenuManager.shutdown();
        }
        if (blockAccessManager != null) {
            blockAccessManager.shutdown();
        }
        if (chatInputService != null) {
            chatInputService.shutdown();
        }
    }

    public void reloadAll() {
        pluginConfig.reload();
        langManager.reload(pluginConfig.getLanguage());
        if (blockAccessManager != null) {
            blockAccessManager.reload();
        }
        if (flagsMenuManager != null) {
            flagsMenuManager.reload();
        } else if (vaultEconomyHook != null) {
            vaultEconomyHook.init();
        }
    }

    public PluginConfig getPluginConfig() {
        return pluginConfig;
    }

    public LangManager getLangManager() {
        return langManager;
    }

    public FoliaScheduler getScheduler() {
        return scheduler;
    }

    public PlatformUi getPlatformUi() {
        return platformUi;
    }

    public ChatInputService getChatInputService() {
        return chatInputService;
    }

    public VaultEconomyHook getVaultEconomyHook() {
        return vaultEconomyHook;
    }

    public FlagsGuiConfig getFlagsGuiConfig() {
        return flagsGuiConfig;
    }

    public RegionBlockAccessManager getBlockAccessManager() {
        return blockAccessManager;
    }

    public RegionFlagsMenuManager getFlagsMenuManager() {
        return flagsMenuManager;
    }

    @SuppressWarnings("deprecation")
    public String getPluginVersionSafe() {
        return getDescription().getVersion();
    }
}
