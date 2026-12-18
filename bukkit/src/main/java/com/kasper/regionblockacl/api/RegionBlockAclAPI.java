package com.kasper.regionblockacl.api;

import com.kasper.regionblockacl.common.model.AccessMode;
import com.kasper.regionblockacl.common.model.BlockCoord;
import com.kasper.regionblockacl.common.model.BlockRule;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.plugin.RegisteredServiceProvider;

/**
 * Public developer API for querying and modifying per-block ACL rules managed by RegionBlockACL.
 */
public interface RegionBlockAclAPI {

    /**
     * Returns the active {@link RegionBlockAclAPI} service registered with Bukkit, or {@code null} if not loaded.
     */
    static RegionBlockAclAPI get() {
        RegisteredServiceProvider<RegionBlockAclAPI> provider =
                Bukkit.getServicesManager().getRegistration(RegionBlockAclAPI.class);
        return provider != null ? provider.getProvider() : null;
    }

    /**
     * Looks up the active rule for the given block (canonicalizing double chests, doors, and beds automatically).
     */
    Optional<BlockRule> getRule(Block block);

    /**
     * Fast check indicating whether any per-block ACL rule is currently registered at the given block
     * (including its canonical double-chest, double-door, or bed anchor).
     */
    default boolean hasRuleAt(Block block) {
        return getRule(block).isPresent();
    }

    /**
     * Looks up a rule directly by its canonical {@link BlockCoord}.
     */
    Optional<BlockRule> getRule(BlockCoord coord);

    /**
     * Returns all active rules inside the given WorldGuard region.
     */
    List<BlockRule> getRegionRules(World world, String regionId);

    /**
     * Evaluates explicit per-block ACL access for a player.
     *
     * @return {@code Boolean.TRUE} if explicitly allowed, {@code Boolean.FALSE} if explicitly denied,
     *         or {@code null} if no per-block rule applies.
     */
    Boolean evaluateAccess(Player player, Block block);

    /**
     * Canonicalizes a physical block (double chest, copper chest, double door, bed) to its deterministic anchor block.
     */
    Block canonicalize(Block block);

    /**
     * Sets or updates an ACL rule on the given block, firing {@link BlockRuleChangeEvent}.
     *
     * @return {@code true} if the rule was applied, {@code false} if cancelled or invalid
     */
    boolean setRule(Block block, String regionId, AccessMode mode, UUID actor, Collection<UUID> trustedPlayers);

    /**
     * Convenience overload setting a rule with an empty whitelist.
     */
    default boolean setRule(Block block, String regionId, AccessMode mode, UUID actor) {
        return setRule(block, regionId, mode, actor, Set.of());
    }

    /**
     * Removes any ACL rule bound to the given block, firing {@link BlockRuleChangeEvent}.
     *
     * @return {@code true} if a rule existed and was removed
     */
    boolean removeRule(Block block);
}
