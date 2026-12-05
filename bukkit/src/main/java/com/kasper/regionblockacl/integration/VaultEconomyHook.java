package com.kasper.regionblockacl.integration;

import com.kasper.regionblockacl.RegionBlockAclPlugin;
import net.milkbowl.vault.economy.Economy;
import net.milkbowl.vault.economy.EconomyResponse;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.RegisteredServiceProvider;

/**
 * Optional soft-hook to Vault Economy for paid WorldGuard flag toggles in {@code /rgflags}.
 *
 * <p>Uses an isolated inner bridge class so {@code net.milkbowl.vault.economy.Economy} is never
 * loaded by the JVM when Vault is absent from the server.
 */
public final class VaultEconomyHook {

    private final RegionBlockAclPlugin plugin;
    private volatile EconomyBridge bridge;

    public VaultEconomyHook(RegionBlockAclPlugin plugin) {
        this.plugin = plugin;
    }

    /**
     * Initializes or refreshes the Vault economy provider according to {@code config.yml}.
     */
    public void init() {
        this.bridge = null;
        if (!plugin.getPluginConfig().isVaultEnabled()) {
            return;
        }
        if (!Bukkit.getPluginManager().isPluginEnabled("Vault")) {
            return;
        }
        try {
            EconomyBridge resolved = VaultEconomyBridge.resolve();
            if (resolved == null) {
                plugin.getLogger().info("[Vault] Vault is installed, but no Economy provider is registered. Flag costs disabled.");
                return;
            }
            this.bridge = resolved;
            plugin.getLogger().info("[Vault] Connected to economy provider: " + resolved.providerName());
        } catch (Throwable ex) {
            this.bridge = null;
            plugin.getLogger().warning("[Vault] Failed to hook Vault economy: " + ex.getMessage());
        }
    }

    public boolean isAvailable() {
        return bridge != null && plugin.getPluginConfig().isVaultEnabled();
    }

    public boolean has(Player player, double amount) {
        if (player == null) {
            return false;
        }
        if (amount <= 0.0) {
            return true;
        }
        EconomyBridge active = this.bridge;
        if (active == null || !plugin.getPluginConfig().isVaultEnabled()) {
            return true;
        }
        try {
            return active.has(player, amount);
        } catch (Throwable ex) {
            plugin.getLogger().warning("[Vault] Balance check failed for " + player.getName() + ": " + ex.getMessage());
            return false;
        }
    }

    public boolean withdraw(Player player, double amount) {
        if (player == null) {
            return false;
        }
        if (amount <= 0.0) {
            return true;
        }
        EconomyBridge active = this.bridge;
        if (active == null || !plugin.getPluginConfig().isVaultEnabled()) {
            return true;
        }
        try {
            return active.withdraw(player, amount);
        } catch (Throwable ex) {
            plugin.getLogger().warning("[Vault] Withdrawal failed for " + player.getName() + ": " + ex.getMessage());
            return false;
        }
    }

    public String format(double amount) {
        EconomyBridge active = this.bridge;
        if (active != null && plugin.getPluginConfig().isVaultEnabled()) {
            try {
                String formatted = active.format(amount);
                if (formatted != null && !formatted.isBlank()) {
                    return formatted;
                }
            } catch (Throwable ignored) {
            }
        }
        return plugin.getPlatformUi().formatNumber(amount);
    }

    private interface EconomyBridge {
        String providerName();

        boolean has(Player player, double amount);

        boolean withdraw(Player player, double amount);

        String format(double amount);
    }

    /**
     * Loaded only when Vault is confirmed enabled.
     */
    private static final class VaultEconomyBridge implements EconomyBridge {
        private final Economy economy;

        private VaultEconomyBridge(Economy economy) {
            this.economy = economy;
        }

        private static EconomyBridge resolve() {
            RegisteredServiceProvider<Economy> rsp = Bukkit.getServicesManager().getRegistration(Economy.class);
            if (rsp == null || rsp.getProvider() == null) {
                return null;
            }
            return new VaultEconomyBridge(rsp.getProvider());
        }

        @Override
        public String providerName() {
            String name = economy.getName();
            return (name != null && !name.isBlank()) ? name : economy.getClass().getSimpleName();
        }

        @Override
        public boolean has(Player player, double amount) {
            return economy.has(player, amount);
        }

        @Override
        public boolean withdraw(Player player, double amount) {
            EconomyResponse response = economy.withdrawPlayer(player, amount);
            return response != null && response.transactionSuccess();
        }

        @Override
        public String format(double amount) {
            return economy.format(amount);
        }
    }
}
