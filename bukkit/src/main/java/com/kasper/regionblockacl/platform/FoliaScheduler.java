package com.kasper.regionblockacl.platform;

import java.lang.reflect.Method;
import java.util.Objects;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;

/**
 * Unified scheduler abstraction supporting Folia regionized threading as well as Paper, Purpur, and Spigot.
 */
public final class FoliaScheduler {

    public interface CancellableTask {
        void cancel();
    }

    private static final CancellableTask NOOP_TASK = () -> { };

    private final Plugin plugin;
    private final boolean folia;

    private final Method getGlobalRegionScheduler;
    private final Method getAsyncScheduler;
    private final Method getRegionScheduler;
    private final Method entityGetScheduler;

    public FoliaScheduler(Plugin plugin) {
        this.plugin = Objects.requireNonNull(plugin, "plugin");
        this.folia = detectFolia();
        if (this.folia) {
            this.getGlobalRegionScheduler = findMethod(Bukkit.class, "getGlobalRegionScheduler");
            this.getAsyncScheduler = findMethod(Bukkit.class, "getAsyncScheduler");
            this.getRegionScheduler = findMethod(Bukkit.class, "getRegionScheduler");
            this.entityGetScheduler = findMethod(Entity.class, "getScheduler");
        } else {
            this.getGlobalRegionScheduler = null;
            this.getAsyncScheduler = null;
            this.getRegionScheduler = null;
            this.entityGetScheduler = null;
        }
    }

    public boolean isFolia() {
        return folia;
    }

    public void runGlobal(Runnable task) {
        Objects.requireNonNull(task, "task");
        if (!plugin.isEnabled()) {
            return;
        }
        if (folia && getGlobalRegionScheduler != null) {
            try {
                Object scheduler = getGlobalRegionScheduler.invoke(null);
                Method execute = scheduler.getClass().getMethod("execute", Plugin.class, Runnable.class);
                execute.invoke(scheduler, plugin, task);
                return;
            } catch (Throwable ex) {
                plugin.getLogger().warning("Folia global scheduler dispatch failed: " + ex.getMessage());
            }
        }
        Bukkit.getScheduler().runTask(plugin, task);
    }

    public void runAsync(Runnable task) {
        Objects.requireNonNull(task, "task");
        if (!plugin.isEnabled()) {
            return;
        }
        if (folia && getAsyncScheduler != null) {
            try {
                Object scheduler = getAsyncScheduler.invoke(null);
                Method runNow = scheduler.getClass().getMethod("runNow", Plugin.class, Consumer.class);
                Consumer<Object> wrapped = ignored -> task.run();
                runNow.invoke(scheduler, plugin, wrapped);
                return;
            } catch (Throwable ex) {
                plugin.getLogger().warning("Folia async scheduler dispatch failed: " + ex.getMessage());
            }
        }
        Bukkit.getScheduler().runTaskAsynchronously(plugin, task);
    }

    public CancellableTask runAsyncLater(Runnable task, long delayTicks) {
        Objects.requireNonNull(task, "task");
        if (!plugin.isEnabled()) {
            return NOOP_TASK;
        }
        long safeDelay = Math.max(1L, delayTicks);
        if (folia && getAsyncScheduler != null) {
            try {
                Object scheduler = getAsyncScheduler.invoke(null);
                Method runDelayed = scheduler.getClass().getMethod(
                        "runDelayed", Plugin.class, Consumer.class, long.class, TimeUnit.class);
                Consumer<Object> wrapped = ignored -> task.run();
                Object handle = runDelayed.invoke(scheduler, plugin, wrapped, safeDelay * 50L, TimeUnit.MILLISECONDS);
                return wrapReflectiveHandle(handle);
            } catch (Throwable ex) {
                plugin.getLogger().warning("Folia delayed async dispatch failed: " + ex.getMessage());
            }
        }
        BukkitTask bukkitTask = Bukkit.getScheduler().runTaskLaterAsynchronously(plugin, task, safeDelay);
        return bukkitTask::cancel;
    }

    public CancellableTask runGlobalTimer(Runnable task, long initialDelayTicks, long periodTicks) {
        Objects.requireNonNull(task, "task");
        if (!plugin.isEnabled()) {
            return NOOP_TASK;
        }
        long safeInitial = Math.max(1L, initialDelayTicks);
        long safePeriod = Math.max(1L, periodTicks);
        if (folia && getGlobalRegionScheduler != null) {
            try {
                Object scheduler = getGlobalRegionScheduler.invoke(null);
                Method runAtFixedRate = scheduler.getClass().getMethod(
                        "runAtFixedRate", Plugin.class, Consumer.class, long.class, long.class);
                Consumer<Object> wrapped = ignored -> task.run();
                Object handle = runAtFixedRate.invoke(scheduler, plugin, wrapped, safeInitial, safePeriod);
                return wrapReflectiveHandle(handle);
            } catch (Throwable ex) {
                plugin.getLogger().warning("Folia timer dispatch failed: " + ex.getMessage());
            }
        }
        BukkitTask bukkitTask = Bukkit.getScheduler().runTaskTimer(plugin, task, safeInitial, safePeriod);
        return bukkitTask::cancel;
    }

    public void runForPlayer(Player player, Runnable task) {
        Objects.requireNonNull(task, "task");
        if (player == null || !plugin.isEnabled()) {
            return;
        }
        if (folia && entityGetScheduler != null) {
            try {
                Object entityScheduler = entityGetScheduler.invoke(player);
                Method run = entityScheduler.getClass().getMethod(
                        "run", Plugin.class, Consumer.class, Runnable.class);
                Consumer<Object> wrapped = ignored -> {
                    if (player.isOnline()) {
                        task.run();
                    }
                };
                run.invoke(entityScheduler, plugin, wrapped, null);
                return;
            } catch (Throwable ex) {
                plugin.getLogger().warning("Folia entity scheduler dispatch failed: " + ex.getMessage());
            }
        }
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (player.isOnline()) {
                task.run();
            }
        });
    }

    public void runAtLocation(Location location, Runnable task) {
        Objects.requireNonNull(task, "task");
        if (location == null || location.getWorld() == null || !plugin.isEnabled()) {
            return;
        }
        if (folia && getRegionScheduler != null) {
            try {
                Object regionScheduler = getRegionScheduler.invoke(null);
                Method execute = regionScheduler.getClass().getMethod(
                        "execute", Plugin.class, Location.class, Runnable.class);
                execute.invoke(regionScheduler, plugin, location, task);
                return;
            } catch (Throwable ex) {
                plugin.getLogger().warning("Folia region scheduler dispatch failed: " + ex.getMessage());
            }
        }
        Bukkit.getScheduler().runTask(plugin, task);
    }

    private static CancellableTask wrapReflectiveHandle(Object handle) {
        if (handle == null) {
            return NOOP_TASK;
        }
        Method cancelMethod = findMethod(handle.getClass(), "cancel");
        if (cancelMethod == null) {
            return NOOP_TASK;
        }
        return () -> {
            try {
                cancelMethod.invoke(handle);
            } catch (Throwable ignored) {
                // Already cancelled or finished
            }
        };
    }

    private static boolean detectFolia() {
        try {
            Class.forName("io.papermc.paper.threadedregions.RegionizedServer");
            return true;
        } catch (ClassNotFoundException ignored) {
            return false;
        }
    }

    private static Method findMethod(Class<?> owner, String name, Class<?>... params) {
        try {
            return owner.getMethod(name, params);
        } catch (NoSuchMethodException ignored) {
            return null;
        }
    }
}
