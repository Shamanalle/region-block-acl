package com.kasper.regionblockacl.api;

import com.kasper.regionblockacl.common.model.BlockCoord;
import com.kasper.regionblockacl.common.model.BlockRule;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;

/**
 * Cancellable Bukkit event fired whenever a per-block ACL rule is created, updated, whitelisted, removed, or cleared.
 */
public final class BlockRuleChangeEvent extends Event implements Cancellable {

    public enum ChangeAction {
        SET,
        UPDATE,
        WHITELIST_UPDATE,
        REMOVE,
        CLEAR_REGION
    }

    private static final HandlerList HANDLERS = new HandlerList();

    private final ChangeAction action;
    private final String world;
    private final String regionId;
    private final BlockCoord coord;
    private final BlockRule previousRule;
    private final BlockRule newRule;
    private final Player actor;
    private boolean cancelled;

    public BlockRuleChangeEvent(
            ChangeAction action,
            String world,
            String regionId,
            BlockCoord coord,
            BlockRule previousRule,
            BlockRule newRule,
            Player actor
    ) {
        this.action = action;
        this.world = world;
        this.regionId = regionId;
        this.coord = coord;
        this.previousRule = previousRule;
        this.newRule = newRule;
        this.actor = actor;
    }

    public ChangeAction getAction() {
        return action;
    }

    public String getWorld() {
        return world;
    }

    public String getRegionId() {
        return regionId;
    }

    /**
     * Returns the canonical block coordinate affected, or {@code null} for {@link ChangeAction#CLEAR_REGION}.
     */
    public BlockCoord getCoord() {
        return coord;
    }

    public BlockRule getPreviousRule() {
        return previousRule;
    }

    public BlockRule getNewRule() {
        return newRule;
    }

    /**
     * Returns the player who initiated the change, or {@code null} when triggered via console or API.
     */
    public Player getActor() {
        return actor;
    }

    @Override
    public boolean isCancelled() {
        return cancelled;
    }

    @Override
    public void setCancelled(boolean cancel) {
        this.cancelled = cancel;
    }

    @Override
    public HandlerList getHandlers() {
        return HANDLERS;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }
}
