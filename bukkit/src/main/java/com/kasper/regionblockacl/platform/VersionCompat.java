package com.kasper.regionblockacl.platform;

import com.kasper.regionblockacl.common.canonical.BlockCanonicalizer;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Locale;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Keyed;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Tag;
import org.bukkit.command.CommandSender;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

/**
 * Cross-version compatibility layer spanning Paper, Spigot, Purpur, and Folia from MC 1.20.4 through 26.4.1+.
 */
public final class VersionCompat {

    private static final Tag<?> TAG_COPPER_CHESTS = findStaticTag("COPPER_CHESTS");
    private static final Tag<?> TAG_COPPER_GOLEM_STATUES = findStaticTag("COPPER_GOLEM_STATUES");
    private static final Tag<?> TAG_WOODEN_SHELVES = findStaticTag("WOODEN_SHELVES");
    private static final Method TAG_IS_TAGGED = findMethod(Tag.class, "isTagged", Keyed.class);

    private static final Particle DUST_PARTICLE = resolveDustParticle();
    private static final ItemFlag EXTRA_HIDE_FLAG = resolveAdditionalTooltipFlag();
    private static final Enchantment GLINT_FALLBACK_ENCHANT = resolveFallbackGlintEnchantment();

    private static final Method META_SET_HIDE_TOOLTIP = findMethod(ItemMeta.class, "setHideTooltip", boolean.class);
    private static final Method META_SET_GLINT_OVERRIDE = findMethod(ItemMeta.class, "setEnchantmentGlintOverride", Boolean.class);
    private static final Method MAT_TRANSLATION_KEY_ADV = findMethod(Material.class, "translationKey");
    private static final Method MAT_TRANSLATION_KEY_SPIGOT = findMethod(Material.class, "getTranslationKey");
    private static final Method MAT_AS_BLOCK_TYPE = findMethod(Material.class, "asBlockType");
    private static final Method MAT_IS_INTERACTABLE = findMethod(Material.class, "isInteractable");

    private static final boolean PAPER_ADVENTURE_AVAILABLE = detectPaperAdventure();
    private static final boolean PAPER_ASYNC_CHAT_EVENT = detectClass("io.papermc.paper.event.player.AsyncChatEvent");
    private static final ProfileTooltipHider PROFILE_TOOLTIP_HIDER = ProfileTooltipHider.init();

    private VersionCompat() {
    }

    public static boolean isCopperChest(Material material) {
        if (material == null) {
            return false;
        }
        return isInTag(TAG_COPPER_CHESTS, material) || BlockCanonicalizer.isCopperChestName(material.name());
    }

    public static boolean isCopperDoor(Material material) {
        return material != null && BlockCanonicalizer.isCopperDoorName(material.name());
    }

    public static boolean isCopperTrapdoor(Material material) {
        return material != null && BlockCanonicalizer.isCopperTrapdoorName(material.name());
    }

    public static boolean isExcludedByTag(Material material) {
        if (material == null || material.isAir()) {
            return true;
        }
        if (BlockCanonicalizer.isExcludedMaterialName(material.name())) {
            return true;
        }
        return Tag.ALL_SIGNS.isTagged(material)
                || Tag.FLOWER_POTS.isTagged(material)
                || Tag.CANDLES.isTagged(material)
                || Tag.CANDLE_CAKES.isTagged(material)
                || isInTag(TAG_COPPER_GOLEM_STATUES, material)
                || isInTag(TAG_WOODEN_SHELVES, material);
    }

    public static boolean isInteractableBlock(Material material) {
        if (material == null || material.isAir()) {
            return false;
        }
        if (MAT_AS_BLOCK_TYPE != null) {
            try {
                Object blockType = MAT_AS_BLOCK_TYPE.invoke(material);
                if (blockType != null) {
                    Method isInteractable = blockType.getClass().getMethod("isInteractable");
                    Object result = isInteractable.invoke(blockType);
                    if (result instanceof Boolean b) {
                        return b;
                    }
                }
            } catch (Throwable ignored) {
                // Fall back to Material#isInteractable below
            }
        }
        if (MAT_IS_INTERACTABLE != null) {
            try {
                Object result = MAT_IS_INTERACTABLE.invoke(material);
                if (result instanceof Boolean b) {
                    return b;
                }
            } catch (Throwable ignored) {
                // Fall through
            }
        }
        return false;
    }

    public static void spawnDustParticle(
            Player player,
            Location location,
            int count,
            double offsetX,
            double offsetY,
            double offsetZ,
            int red,
            int green,
            int blue,
            float size
    ) {
        if (player == null || location == null || DUST_PARTICLE == null) {
            return;
        }
        int r = clampColor(red);
        int g = clampColor(green);
        int b = clampColor(blue);
        try {
            Particle.DustOptions options = new Particle.DustOptions(Color.fromRGB(r, g, b), size);
            player.spawnParticle(DUST_PARTICLE, location, count, offsetX, offsetY, offsetZ, 0.0, options);
        } catch (Throwable ignored) {
            // Silently ignore particle errors on non-standard clients
        }
    }

    public static void playSound(Player player, String soundKey, float volume, float pitch) {
        if (player == null || soundKey == null || soundKey.isBlank()) {
            return;
        }
        try {
            player.playSound(player.getLocation(), soundKey, volume, pitch);
        } catch (Throwable ignored) {
            // Silently ignore missing sound keys across MC versions
        }
    }

    public static void applyHideTooltip(ItemMeta meta) {
        if (meta == null || META_SET_HIDE_TOOLTIP == null) {
            return;
        }
        try {
            META_SET_HIDE_TOOLTIP.invoke(meta, Boolean.TRUE);
        } catch (Throwable ignored) {
            // Not supported on 1.20.4
        }
    }

    public static void applyGlint(ItemMeta meta) {
        if (meta == null) {
            return;
        }
        if (META_SET_GLINT_OVERRIDE != null) {
            try {
                META_SET_GLINT_OVERRIDE.invoke(meta, Boolean.TRUE);
                return;
            } catch (Throwable ignored) {
                // Fall back to hidden enchantment
            }
        }
        if (GLINT_FALLBACK_ENCHANT != null) {
            meta.addEnchant(GLINT_FALLBACK_ENCHANT, 1, true);
            meta.addItemFlags(ItemFlag.HIDE_ENCHANTS);
        }
    }

    public static void applyHideItemFlags(ItemMeta meta) {
        if (meta == null) {
            return;
        }
        meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES, ItemFlag.HIDE_ENCHANTS);
        if (EXTRA_HIDE_FLAG != null) {
            meta.addItemFlags(EXTRA_HIDE_FLAG);
        }
    }

    /**
     * Hides Minecraft 1.21.5+ profile metadata lines (e.g., "Dynamic") on player head GUI items on Paper.
     */
    public static void hideProfileTooltip(ItemStack stack) {
        if (stack != null && stack.getType() == Material.PLAYER_HEAD && PROFILE_TOOLTIP_HIDER != null) {
            PROFILE_TOOLTIP_HIDER.apply(stack);
        }
    }

    public static String materialTranslationKey(Material material) {
        if (material == null) {
            return "block.minecraft.stone";
        }
        if (MAT_TRANSLATION_KEY_ADV != null) {
            try {
                Object val = MAT_TRANSLATION_KEY_ADV.invoke(material);
                if (val instanceof String s && !s.isBlank()) {
                    return s;
                }
            } catch (Throwable ignored) {
                // Fall through
            }
        }
        if (MAT_TRANSLATION_KEY_SPIGOT != null) {
            try {
                Object val = MAT_TRANSLATION_KEY_SPIGOT.invoke(material);
                if (val instanceof String s && !s.isBlank()) {
                    return s;
                }
            } catch (Throwable ignored) {
                // Fall through
            }
        }
        String prefix = material.isBlock() ? "block.minecraft." : "item.minecraft.";
        return prefix + material.name().toLowerCase(Locale.ROOT);
    }

    public static boolean isPaperAdventureAvailable() {
        return PAPER_ADVENTURE_AVAILABLE;
    }

    public static boolean hasPaperAsyncChatEvent() {
        return PAPER_ASYNC_CHAT_EVENT;
    }

    public static Material matchMaterialSafe(String name, Material fallback) {
        if (name != null && !name.isBlank()) {
            String trimmed = name.trim();
            if (trimmed.regionMatches(true, 0, "minecraft:", 0, "minecraft:".length())) {
                trimmed = trimmed.substring("minecraft:".length());
            }
            Material matched = Material.matchMaterial(trimmed);
            if (matched != null && !matched.isAir() && matched.isItem()) {
                return matched;
            }
        }
        return fallback != null ? fallback : Material.CHEST;
    }

    public static ItemStack safeIconStack(String materialName, Material fallback) {
        Material mat = matchMaterialSafe(materialName, fallback);
        return new ItemStack(mat);
    }

    private static boolean isInTag(Tag<?> tag, Material material) {
        if (tag == null || material == null || TAG_IS_TAGGED == null) {
            return false;
        }
        try {
            Object res = TAG_IS_TAGGED.invoke(tag, material);
            return Boolean.TRUE.equals(res);
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static Tag<?> findStaticTag(String fieldName) {
        try {
            Field field = Tag.class.getField(fieldName);
            Object val = field.get(null);
            return (val instanceof Tag<?> tag) ? tag : null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static Particle resolveDustParticle() {
        try {
            return Particle.valueOf("DUST");
        } catch (IllegalArgumentException ignored) {
            try {
                return Particle.valueOf("REDSTONE");
            } catch (IllegalArgumentException ignored2) {
                return null;
            }
        }
    }

    private static ItemFlag resolveAdditionalTooltipFlag() {
        try {
            return ItemFlag.valueOf("HIDE_ADDITIONAL_TOOLTIP");
        } catch (IllegalArgumentException ignored) {
            try {
                return ItemFlag.valueOf("HIDE_POTION_EFFECTS");
            } catch (IllegalArgumentException ignored2) {
                return null;
            }
        }
    }

    private static Enchantment resolveFallbackGlintEnchantment() {
        for (String fieldName : new String[]{"UNBREAKING", "DURABILITY", "LUCK_OF_THE_SEA", "LUCK"}) {
            try {
                Field f = Enchantment.class.getField(fieldName);
                Object v = f.get(null);
                if (v instanceof Enchantment ench) {
                    return ench;
                }
            } catch (Throwable ignored) {
                // Try next
            }
        }
        return null;
    }

    private static boolean detectPaperAdventure() {
        try {
            Class<?> componentClass = Class.forName("net.kyori.adventure.text.Component");
            CommandSender.class.getMethod("sendMessage", componentClass);
            ItemMeta.class.getMethod("displayName", componentClass);
            Bukkit.class.getMethod("createInventory", InventoryHolder.class, int.class, componentClass);
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static boolean detectClass(String className) {
        try {
            Class.forName(className);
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

    private static int clampColor(int value) {
        return Math.max(0, Math.min(255, value));
    }

    private static final class ProfileTooltipHider {
        private final Method setDataMethod;
        private final Object tooltipDisplayType;
        private final Object hideProfileDisplay;

        private ProfileTooltipHider(Method setDataMethod, Object tooltipDisplayType, Object hideProfileDisplay) {
            this.setDataMethod = setDataMethod;
            this.tooltipDisplayType = tooltipDisplayType;
            this.hideProfileDisplay = hideProfileDisplay;
        }

        static ProfileTooltipHider init() {
            try {
                Class<?> dataTypesClass = Class.forName("io.papermc.paper.datacomponent.DataComponentTypes");
                Class<?> dataTypeClass = Class.forName("io.papermc.paper.datacomponent.DataComponentType");
                Class<?> valuedTypeClass = Class.forName("io.papermc.paper.datacomponent.DataComponentType$Valued");
                Class<?> tooltipDisplayClass = Class.forName("io.papermc.paper.datacomponent.item.TooltipDisplay");

                Object tooltipDisplayType = dataTypesClass.getField("TOOLTIP_DISPLAY").get(null);
                Object profileType = dataTypesClass.getField("PROFILE").get(null);
                Object builder = tooltipDisplayClass.getMethod("tooltipDisplay").invoke(null);

                Object singleArray = java.lang.reflect.Array.newInstance(dataTypeClass, 1);
                java.lang.reflect.Array.set(singleArray, 0, profileType);
                Method addHidden = builder.getClass().getMethod("addHiddenComponents", singleArray.getClass());
                addHidden.invoke(builder, singleArray);
                Object built = builder.getClass().getMethod("build").invoke(builder);

                Method setData = ItemStack.class.getMethod("setData", valuedTypeClass, Object.class);
                return new ProfileTooltipHider(setData, tooltipDisplayType, built);
            } catch (Throwable ignored) {
                return null;
            }
        }

        void apply(ItemStack stack) {
            try {
                setDataMethod.invoke(stack, tooltipDisplayType, hideProfileDisplay);
            } catch (Throwable ignored) {
                // Ignore if Paper data component API differs
            }
        }
    }
}
