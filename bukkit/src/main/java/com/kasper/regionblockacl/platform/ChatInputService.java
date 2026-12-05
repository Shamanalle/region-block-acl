package com.kasper.regionblockacl.platform;

import io.papermc.paper.event.player.AsyncChatEvent;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.Plugin;

/**
 * Cross-platform chat input prompt service supporting Paper {@code AsyncChatEvent} and Spigot
 * {@code AsyncPlayerChatEvent} with Folia-safe callback dispatch.
 */
public final class ChatInputService implements Listener {

    private record PendingPrompt(
            long token,
            long expiresAtMs,
            Consumer<String> onInput,
            Runnable onTimeout,
            FoliaScheduler.CancellableTask timeoutTask
    ) {
    }

    private final Plugin plugin;
    private final FoliaScheduler scheduler;
    private final Map<UUID, PendingPrompt> pending = new ConcurrentHashMap<>();
    private long nextToken = 1L;

    public ChatInputService(Plugin plugin, FoliaScheduler scheduler) {
        this.plugin = Objects.requireNonNull(plugin, "plugin");
        this.scheduler = Objects.requireNonNull(scheduler, "scheduler");
    }

    public void registerListeners() {
        Bukkit.getPluginManager().registerEvents(this, plugin);
        if (VersionCompat.hasPaperAsyncChatEvent()) {
            Bukkit.getPluginManager().registerEvents(new PaperChatListener(this), plugin);
        } else {
            Bukkit.getPluginManager().registerEvents(new SpigotChatListener(this), plugin);
        }
    }

    public void awaitInput(Player player, long timeoutMs, Consumer<String> onInput, Runnable onTimeout) {
        if (player == null || onInput == null) {
            return;
        }
        UUID uid = player.getUniqueId();
        long safeTimeoutMs = Math.max(1_000L, timeoutMs);
        long token;
        synchronized (this) {
            token = nextToken++;
        }
        long expiresAt = System.currentTimeMillis() + safeTimeoutMs;
        long delayTicks = Math.max(20L, (safeTimeoutMs + 49L) / 50L);

        FoliaScheduler.CancellableTask timeoutTask = scheduler.runAsyncLater(() -> {
            PendingPrompt current = pending.get(uid);
            if (current != null && current.token() == token && pending.remove(uid, current)) {
                if (onTimeout != null) {
                    Player online = Bukkit.getPlayer(uid);
                    if (online != null && online.isOnline()) {
                        scheduler.runForPlayer(online, onTimeout);
                    }
                }
            }
        }, delayTicks);

        PendingPrompt previous = pending.put(uid, new PendingPrompt(token, expiresAt, onInput, onTimeout, timeoutTask));
        if (previous != null && previous.timeoutTask() != null) {
            previous.timeoutTask().cancel();
        }
    }

    public boolean hasPendingInput(UUID playerId) {
        if (playerId == null) {
            return false;
        }
        PendingPrompt prompt = pending.get(playerId);
        if (prompt == null) {
            return false;
        }
        if (System.currentTimeMillis() > prompt.expiresAtMs()) {
            if (pending.remove(playerId, prompt) && prompt.timeoutTask() != null) {
                prompt.timeoutTask().cancel();
            }
            return false;
        }
        return true;
    }

    public void cancelInput(UUID playerId) {
        if (playerId == null) {
            return;
        }
        PendingPrompt removed = pending.remove(playerId);
        if (removed != null && removed.timeoutTask() != null) {
            removed.timeoutTask().cancel();
        }
    }

    public void clearPlayer(UUID playerId) {
        cancelInput(playerId);
    }

    public void shutdown() {
        for (PendingPrompt prompt : pending.values()) {
            if (prompt.timeoutTask() != null) {
                prompt.timeoutTask().cancel();
            }
        }
        pending.clear();
    }

    boolean handleIncomingChat(Player player, String plainText) {
        if (player == null) {
            return false;
        }
        UUID uid = player.getUniqueId();
        PendingPrompt prompt = pending.get(uid);
        if (prompt == null) {
            return false;
        }
        if (!pending.remove(uid, prompt)) {
            return false;
        }
        if (prompt.timeoutTask() != null) {
            prompt.timeoutTask().cancel();
        }
        if (System.currentTimeMillis() > prompt.expiresAtMs()) {
            if (prompt.onTimeout() != null) {
                scheduler.runForPlayer(player, prompt.onTimeout());
            }
            return false;
        }
        String text = plainText == null ? "" : plainText;
        scheduler.runForPlayer(player, () -> prompt.onInput().accept(text));
        return true;
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        clearPlayer(event.getPlayer().getUniqueId());
    }

    @EventHandler
    public void onPlayerWorldChange(PlayerChangedWorldEvent event) {
        clearPlayer(event.getPlayer().getUniqueId());
    }

    private static final class PaperChatListener implements Listener {
        private final ChatInputService owner;

        PaperChatListener(ChatInputService owner) {
            this.owner = owner;
        }

        @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = false)
        public void onPaperChat(AsyncChatEvent event) {
            Player player = event.getPlayer();
            if (!owner.hasPendingInput(player.getUniqueId())) {
                return;
            }
            String plain = PlainTextComponentSerializer.plainText().serialize(event.message());
            if (owner.handleIncomingChat(player, plain)) {
                event.setCancelled(true);
            }
        }
    }

    @SuppressWarnings("deprecation")
    private static final class SpigotChatListener implements Listener {
        private final ChatInputService owner;

        SpigotChatListener(ChatInputService owner) {
            this.owner = owner;
        }

        @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = false)
        public void onSpigotChat(AsyncPlayerChatEvent event) {
            Player player = event.getPlayer();
            if (!owner.hasPendingInput(player.getUniqueId())) {
                return;
            }
            if (owner.handleIncomingChat(player, event.getMessage())) {
                event.setCancelled(true);
            }
        }
    }
}
