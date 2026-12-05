package com.kasper.regionblockacl.integration;

import com.kasper.regionblockacl.config.PluginConfig;
import java.lang.reflect.Method;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.Sign;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.type.WallSign;
import org.bukkit.block.sign.Side;
import org.bukkit.block.sign.SignSide;

/**
 * Soft-reflection compatibility layer protecting blocks owned by popular chest-shop plugins
 * (QuickShop-Hikari, QuickShop-Reremake, ChestShop, and configurable sign-shop headers).
 */
public final class ShopCompatibilityService {

    private static final BlockFace[] SHOP_SIGN_FACES = {
            BlockFace.UP, BlockFace.NORTH, BlockFace.EAST, BlockFace.SOUTH, BlockFace.WEST
    };
    private static final Pattern COLOR_STRIP_PATTERN = Pattern.compile("(?i)[&§][0-9a-fk-orx]");

    private final PluginConfig config;

    private boolean quickShopChecked;
    private Object quickShopManager;
    private Method quickShopLookup;

    private boolean chestShopChecked;
    private Method chestShopIsValidBlock;

    public ShopCompatibilityService(PluginConfig config) {
        this.config = config;
    }

    public void resetHooks() {
        this.quickShopChecked = false;
        this.quickShopManager = null;
        this.quickShopLookup = null;
        this.chestShopChecked = false;
        this.chestShopIsValidBlock = null;
    }

    /**
     * Checks whether the given single block belongs to a protected player shop.
     */
    public boolean isShopBlock(Block block) {
        if (block == null || !config.isShopProtectionEnabled()) {
            return false;
        }
        if (config.isQuickShopHookEnabled() && isQuickShopBlock(block)) {
            return true;
        }
        if (config.isChestShopHookEnabled() && isChestShopBlock(block)) {
            return true;
        }
        return hasShopHeaderSign(block);
    }

    /**
     * Checks whether any physical part of a block (such as both halves of a double chest) is a player shop.
     */
    public boolean isShopArea(Block rawBlock, List<Block> physicalParts) {
        if (!config.isShopProtectionEnabled()) {
            return false;
        }
        if (isShopBlock(rawBlock)) {
            return true;
        }
        if (physicalParts != null) {
            for (Block part : physicalParts) {
                if (isShopBlock(part)) {
                    return true;
                }
            }
        }
        return false;
    }

    private boolean isQuickShopBlock(Block block) {
        if (!quickShopChecked) {
            quickShopChecked = true;
            initQuickShopReflection();
        }
        if (quickShopManager == null || quickShopLookup == null) {
            return false;
        }
        try {
            Object shop = quickShopLookup.invoke(quickShopManager, block.getLocation());
            return shop != null;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private void initQuickShopReflection() {
        boolean hikari = Bukkit.getPluginManager().isPluginEnabled("QuickShop-Hikari");
        boolean legacy = Bukkit.getPluginManager().isPluginEnabled("QuickShop");
        if (!hikari && !legacy) {
            return;
        }
        String[] apiClasses = {
                "com.ghostchu.quickshop.api.QuickShopAPI",
                "org.maxgamer.quickshop.api.QuickShopAPI"
        };
        for (String apiClassName : apiClasses) {
            try {
                Class<?> apiClass = Class.forName(apiClassName);
                Method getInstance = apiClass.getMethod("getInstance");
                Object api = getInstance.invoke(null);
                if (api == null) {
                    continue;
                }
                Method getShopManager = api.getClass().getMethod("getShopManager");
                Object manager = getShopManager.invoke(api);
                if (manager == null) {
                    continue;
                }
                Method lookup = findMethod(manager.getClass(), "getShopIncludeAttached", Location.class);
                if (lookup == null) {
                    lookup = findMethod(manager.getClass(), "getShop", Location.class);
                }
                if (lookup != null) {
                    this.quickShopManager = manager;
                    this.quickShopLookup = lookup;
                    return;
                }
            } catch (Throwable ignored) {
                // Try next QuickShop variant
            }
        }
    }

    private boolean isChestShopBlock(Block block) {
        if (!chestShopChecked) {
            chestShopChecked = true;
            if (Bukkit.getPluginManager().isPluginEnabled("ChestShop")) {
                try {
                    Class<?> signClass = Class.forName("com.Acrobot.ChestShop.Signs.ChestShopSign");
                    this.chestShopIsValidBlock = signClass.getMethod("isValid", Block.class);
                } catch (Throwable ignored) {
                    this.chestShopIsValidBlock = null;
                }
            }
        }
        if (chestShopIsValidBlock == null) {
            return false;
        }
        try {
            if (Boolean.TRUE.equals(chestShopIsValidBlock.invoke(null, block))) {
                return true;
            }
            for (BlockFace face : SHOP_SIGN_FACES) {
                Block neighbor = block.getRelative(face);
                if (isSignAttachedTo(neighbor, block, face)
                        && Boolean.TRUE.equals(chestShopIsValidBlock.invoke(null, neighbor))) {
                    return true;
                }
            }
        } catch (Throwable ignored) {
            return false;
        }
        return false;
    }

    private boolean hasShopHeaderSign(Block block) {
        List<String> headers = config.getSignShopHeaders();
        if (headers.isEmpty()) {
            return false;
        }
        if (matchesShopSign(block, headers)) {
            return true;
        }
        for (BlockFace face : SHOP_SIGN_FACES) {
            Block neighbor = block.getRelative(face);
            if (isSignAttachedTo(neighbor, block, face) && matchesShopSign(neighbor, headers)) {
                return true;
            }
        }
        return false;
    }

    private static boolean isSignAttachedTo(Block candidateSign, Block container, BlockFace fromContainerToSign) {
        if (candidateSign == null || !(candidateSign.getState() instanceof Sign)) {
            return false;
        }
        BlockData data = candidateSign.getBlockData();
        if (data instanceof WallSign wallSign) {
            BlockFace attachedTo = wallSign.getFacing().getOppositeFace();
            return candidateSign.getRelative(attachedTo).equals(container);
        }
        return fromContainerToSign == BlockFace.UP;
    }

    @SuppressWarnings("deprecation")
    private static boolean matchesShopSign(Block block, List<String> headersLower) {
        if (block == null || !(block.getState() instanceof Sign sign)) {
            return false;
        }
        for (Side side : new Side[]{Side.FRONT, Side.BACK}) {
            SignSide signSide = sign.getSide(side);
            String firstLine = signSide.getLine(0);
            if (firstLine == null || firstLine.isBlank()) {
                continue;
            }
            String clean = COLOR_STRIP_PATTERN.matcher(firstLine).replaceAll("").trim().toLowerCase(Locale.ROOT);
            if (headersLower.contains(clean)) {
                return true;
            }
        }
        return false;
    }

    private static Method findMethod(Class<?> owner, String name, Class<?>... params) {
        try {
            return owner.getMethod(name, params);
        } catch (NoSuchMethodException ignored) {
            return null;
        }
    }
}
