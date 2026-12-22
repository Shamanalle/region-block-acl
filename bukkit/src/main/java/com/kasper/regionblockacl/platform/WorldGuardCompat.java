package com.kasper.regionblockacl.platform;

import com.sk89q.worldedit.bukkit.BukkitAdapter;
import com.sk89q.worldedit.math.BlockVector3;
import com.sk89q.worldguard.LocalPlayer;
import com.sk89q.worldguard.WorldGuard;
import com.sk89q.worldguard.bukkit.WorldGuardPlugin;
import com.sk89q.worldguard.protection.flags.Flag;
import com.sk89q.worldguard.protection.flags.registry.FlagRegistry;
import com.sk89q.worldguard.protection.managers.RegionManager;
import com.sk89q.worldguard.protection.regions.ProtectedRegion;
import com.sk89q.worldguard.protection.regions.RegionContainer;
import com.sk89q.worldguard.session.Session;
import java.lang.reflect.Method;
import java.util.Locale;
import java.util.logging.Logger;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;

/**
 * Safe bridge over WorldGuard 7.0.9+ and WorldEdit 7.2/7.3+ APIs.
 */
public final class WorldGuardCompat {

    private static final class VectorAccessors {
        static final Method X = resolveVectorAccessor("x", "getBlockX");
        static final Method Y = resolveVectorAccessor("y", "getBlockY");
        static final Method Z = resolveVectorAccessor("z", "getBlockZ");
    }

    private WorldGuardCompat() {
    }

    public static boolean isAvailable() {
        try {
            return Bukkit.getPluginManager().isPluginEnabled("WorldGuard")
                    && WorldGuard.getInstance() != null
                    && WorldGuardPlugin.inst() != null;
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static RegionManager getRegionManager(World world) {
        if (world == null || !isAvailable()) {
            return null;
        }
        try {
            RegionContainer container = WorldGuard.getInstance().getPlatform().getRegionContainer();
            return container != null ? container.get(BukkitAdapter.adapt(world)) : null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    public static LocalPlayer wrapPlayer(Player player) {
        if (player == null || !isAvailable()) {
            return null;
        }
        try {
            return WorldGuardPlugin.inst().wrapPlayer(player);
        } catch (Throwable ignored) {
            return null;
        }
    }

    public static Flag<?> getFlagByName(String name) {
        if (name == null || name.isBlank() || !isAvailable()) {
            return null;
        }
        try {
            FlagRegistry registry = WorldGuard.getInstance().getFlagRegistry();
            if (registry == null) {
                return null;
            }
            Flag<?> exact = registry.get(name.trim());
            if (exact != null) {
                return exact;
            }
            return registry.get(name.trim().toLowerCase(Locale.ROOT));
        } catch (Throwable ignored) {
            return null;
        }
    }

    public static int x(BlockVector3 vector) {
        return invokeVectorInt(vector, VectorAccessors.X);
    }

    public static int y(BlockVector3 vector) {
        return invokeVectorInt(vector, VectorAccessors.Y);
    }

    public static int z(BlockVector3 vector) {
        return invokeVectorInt(vector, VectorAccessors.Z);
    }

    public static void saveRegionManager(RegionManager rm, Logger logger, String context) {
        if (rm == null) {
            return;
        }
        try {
            if (!rm.saveChanges()) {
                rm.save();
            }
        } catch (Throwable ex) {
            if (logger != null) {
                logger.warning("[RegionBlockACL] Failed to save WorldGuard regions ("
                        + (context != null ? context : "unknown") + "): " + ex.getMessage());
            }
        }
    }

    public static boolean isOwner(ProtectedRegion region, Player player, LocalPlayer localPlayer) {
        if (region == null || player == null) {
            return false;
        }
        return (localPlayer != null && region.isOwner(localPlayer))
                || region.getOwners().contains(player.getUniqueId())
                || region.getOwners().contains(player.getName());
    }

    public static boolean isMemberOrOwner(ProtectedRegion region, Player player, LocalPlayer localPlayer) {
        if (region == null || player == null) {
            return false;
        }
        return isOwner(region, player, localPlayer)
                || (localPlayer != null && region.isMember(localPlayer))
                || region.getMembers().contains(player.getUniqueId())
                || region.getMembers().contains(player.getName());
    }

    public static void refreshSessionsInRegion(World world, ProtectedRegion region) {
        if (world == null || region == null || !isAvailable()) {
            return;
        }
        for (Player online : world.getPlayers()) {
            Location loc = online.getLocation();
            if (!region.contains(BlockVector3.at(loc.getBlockX(), loc.getBlockY(), loc.getBlockZ()))) {
                continue;
            }
            try {
                LocalPlayer lp = wrapPlayer(online);
                if (lp == null) {
                    continue;
                }
                Session session = WorldGuard.getInstance().getPlatform().getSessionManager().getIfPresent(lp);
                if (session != null) {
                    session.resetState(lp);
                }
            } catch (Throwable ignored) {
                // Ignore session refresh errors during player disconnect/world switch
            }
        }
    }

    public static ProtectedRegion findRegionCaseInsensitive(RegionManager rm, String regionId) {
        if (rm == null || regionId == null || regionId.isBlank()) {
            return null;
        }
        ProtectedRegion exact = rm.getRegion(regionId);
        if (exact != null) {
            return exact;
        }
        for (ProtectedRegion candidate : rm.getRegions().values()) {
            if (candidate.getId().equalsIgnoreCase(regionId)) {
                return candidate;
            }
        }
        return null;
    }

    private static Method resolveVectorAccessor(String primaryName, String legacyName) {
        try {
            return BlockVector3.class.getMethod(primaryName);
        } catch (Throwable ignored) {
            try {
                return BlockVector3.class.getMethod(legacyName);
            } catch (Throwable ignored2) {
                return null;
            }
        }
    }

    private static int invokeVectorInt(BlockVector3 vector, Method accessor) {
        if (vector == null || accessor == null) {
            return 0;
        }
        try {
            Object val = accessor.invoke(vector);
            return (val instanceof Number n) ? n.intValue() : 0;
        } catch (Throwable ignored) {
            return 0;
        }
    }
}
