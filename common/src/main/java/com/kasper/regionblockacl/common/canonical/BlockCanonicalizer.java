package com.kasper.regionblockacl.common.canonical;

import com.kasper.regionblockacl.common.model.BlockCoord;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;

/**
 * Pure-Java deterministic 1-to-1 physical block coordinate canonicalizer and material compatibility rules.
 */
public final class BlockCanonicalizer {

    public enum CardinalFacing {
        NORTH(0, -1),
        EAST(1, 0),
        SOUTH(0, 1),
        WEST(-1, 0);

        private final int dx;
        private final int dz;

        CardinalFacing(int dx, int dz) {
            this.dx = dx;
            this.dz = dz;
        }

        public int dx() {
            return dx;
        }

        public int dz() {
            return dz;
        }

        public CardinalFacing opposite() {
            return switch (this) {
                case NORTH -> SOUTH;
                case EAST -> WEST;
                case SOUTH -> NORTH;
                case WEST -> EAST;
            };
        }

        public CardinalFacing rotateClockWise() {
            return BlockCanonicalizer.rotateClockWise(this);
        }

        public CardinalFacing rotateCounterClockWise() {
            return BlockCanonicalizer.rotateCounterClockWise(this);
        }
    }

    public enum HingeSide {
        LEFT,
        RIGHT;

        public HingeSide opposite() {
            return this == LEFT ? RIGHT : LEFT;
        }
    }

    public enum ChestHalf {
        SINGLE,
        LEFT,
        RIGHT;

        public ChestHalf opposite() {
            return switch (this) {
                case LEFT -> RIGHT;
                case RIGHT -> LEFT;
                case SINGLE -> SINGLE;
            };
        }
    }

    public enum VerticalHalf {
        BOTTOM,
        TOP
    }

    public enum BedPart {
        FOOT,
        HEAD
    }

    private static final Set<String> EXCLUDED_EXACT = Set.of(
            "AIR",
            "CAVE_AIR",
            "VOID_AIR",
            "TNT",
            "BEDROCK",
            "BARRIER",
            "COMMAND_BLOCK",
            "REPEATING_COMMAND_BLOCK",
            "CHAIN_COMMAND_BLOCK",
            "SPAWNER",
            "END_PORTAL_FRAME",
            "RESPAWN_ANCHOR",
            "LIGHT",
            "VAULT",
            "TRIAL_SPAWNER",
            "JIGSAW",
            "STRUCTURE_BLOCK",
            "TEST_BLOCK",
            "TEST_INSTANCE_BLOCK",
            "REPEATER",
            "COMPARATOR",
            "DAYLIGHT_DETECTOR",
            "CAKE",
            "DRAGON_EGG",
            "DECORATED_POT",
            "CHISELED_BOOKSHELF",
            "FLOWER_POT",
            "CANDLE",
            "CANDLE_CAKE"
    );

    private BlockCanonicalizer() {
    }

    /**
     * Deterministic tie-breaker for multi-block structures (double chests and double doors):
     * smaller X wins; on equal X, smaller Z wins.
     */
    public static boolean isPreferredAnchor(int x1, int z1, int x2, int z2) {
        return x1 < x2 || (x1 == x2 && z1 < z2);
    }

    public static boolean isPreferredAnchor(BlockCoord candidate, BlockCoord current) {
        Objects.requireNonNull(candidate, "candidate");
        Objects.requireNonNull(current, "current");
        return isPreferredAnchor(candidate.x(), candidate.z(), current.x(), current.z());
    }

    public static CardinalFacing rotateClockWise(CardinalFacing face) {
        Objects.requireNonNull(face, "face");
        return switch (face) {
            case NORTH -> CardinalFacing.EAST;
            case EAST -> CardinalFacing.SOUTH;
            case SOUTH -> CardinalFacing.WEST;
            case WEST -> CardinalFacing.NORTH;
        };
    }

    public static CardinalFacing rotateCounterClockWise(CardinalFacing face) {
        Objects.requireNonNull(face, "face");
        return switch (face) {
            case NORTH -> CardinalFacing.WEST;
            case WEST -> CardinalFacing.SOUTH;
            case SOUTH -> CardinalFacing.EAST;
            case EAST -> CardinalFacing.NORTH;
        };
    }

    public static CardinalFacing doubleDoorPartnerDirection(CardinalFacing facing, HingeSide hinge) {
        Objects.requireNonNull(facing, "facing");
        Objects.requireNonNull(hinge, "hinge");
        return hinge == HingeSide.LEFT
                ? rotateClockWise(facing)
                : rotateCounterClockWise(facing);
    }

    public static CardinalFacing[] perpendicularFacings(CardinalFacing facing) {
        Objects.requireNonNull(facing, "facing");
        return new CardinalFacing[]{
                rotateClockWise(facing),
                rotateCounterClockWise(facing)
        };
    }

    /**
     * Canonicalizes any half of a single or double door to a single deterministic bottom-half coordinate.
     */
    public static BlockCoord canonicalizeDoubleDoor(
            BlockCoord coord,
            VerticalHalf half,
            CardinalFacing facing,
            HingeSide hinge,
            boolean hasMatchingPartner,
            boolean sameRegionContext
    ) {
        Objects.requireNonNull(coord, "coord");
        Objects.requireNonNull(half, "half");
        Objects.requireNonNull(facing, "facing");
        Objects.requireNonNull(hinge, "hinge");

        BlockCoord bottom = half == VerticalHalf.TOP ? coord.offset(0, -1, 0) : coord;
        if (!hasMatchingPartner || !sameRegionContext) {
            return bottom;
        }
        CardinalFacing partnerDir = doubleDoorPartnerDirection(facing, hinge);
        BlockCoord partner = bottom.offset(partnerDir.dx(), 0, partnerDir.dz());
        return isPreferredAnchor(partner, bottom) ? partner : bottom;
    }

    /**
     * Canonicalizes either part of a bed to its FOOT coordinate.
     */
    public static BlockCoord canonicalizeBed(BlockCoord coord, BedPart part, CardinalFacing facing) {
        Objects.requireNonNull(coord, "coord");
        Objects.requireNonNull(part, "part");
        Objects.requireNonNull(facing, "facing");

        if (part == BedPart.HEAD) {
            CardinalFacing toFoot = facing.opposite();
            return coord.offset(toFoot.dx(), 0, toFoot.dz());
        }
        return coord;
    }

    /**
     * Canonicalizes either half of a double chest to the preferred deterministic anchor coordinate.
     */
    public static BlockCoord canonicalizeDoubleChest(
            BlockCoord coord,
            ChestHalf chestHalf,
            CardinalFacing facing,
            BlockCoord partnerCoord
    ) {
        Objects.requireNonNull(coord, "coord");
        Objects.requireNonNull(chestHalf, "chestHalf");
        Objects.requireNonNull(facing, "facing");

        if (chestHalf == ChestHalf.SINGLE || partnerCoord == null) {
            return coord;
        }
        return isPreferredAnchor(partnerCoord, coord) ? partnerCoord : coord;
    }

    public static boolean isCopperChestName(String materialName) {
        if (materialName == null || materialName.isBlank()) {
            return false;
        }
        return materialName.toUpperCase(Locale.ROOT).endsWith("COPPER_CHEST");
    }

    public static boolean isCopperDoorName(String materialName) {
        if (materialName == null || materialName.isBlank()) {
            return false;
        }
        return materialName.toUpperCase(Locale.ROOT).endsWith("COPPER_DOOR");
    }

    public static boolean isCopperTrapdoorName(String materialName) {
        if (materialName == null || materialName.isBlank()) {
            return false;
        }
        return materialName.toUpperCase(Locale.ROOT).endsWith("COPPER_TRAPDOOR");
    }

    public static boolean isCopperBulbName(String materialName) {
        if (materialName == null || materialName.isBlank()) {
            return false;
        }
        return materialName.toUpperCase(Locale.ROOT).endsWith("COPPER_BULB");
    }

    public static boolean isChestMaterialName(String materialName) {
        if (materialName == null || materialName.isBlank()) {
            return false;
        }
        String upper = materialName.toUpperCase(Locale.ROOT);
        return "CHEST".equals(upper) || "TRAPPED_CHEST".equals(upper) || isCopperChestName(upper);
    }

    public static boolean canChestsMerge(String matA, String matB) {
        if (matA == null || matB == null || matA.isBlank() || matB.isBlank()) {
            return false;
        }
        String a = matA.toUpperCase(Locale.ROOT);
        String b = matB.toUpperCase(Locale.ROOT);
        if ("CHEST".equals(a) || "TRAPPED_CHEST".equals(a)) {
            return a.equals(b);
        }
        return isCopperChestName(a) && isCopperChestName(b);
    }

    public static boolean canDoorsPair(String matA, String matB) {
        if (matA == null || matB == null || matA.isBlank() || matB.isBlank()) {
            return false;
        }
        String a = matA.toUpperCase(Locale.ROOT);
        String b = matB.toUpperCase(Locale.ROOT);
        return a.equals(b) || (isCopperDoorName(a) && isCopperDoorName(b));
    }

    public static String materialFamily(String materialName) {
        if (materialName == null || materialName.isBlank()) {
            return null;
        }
        String upper = materialName.toUpperCase(Locale.ROOT);
        if (upper.endsWith("COPPER_CHEST")) {
            return "COPPER_CHEST";
        }
        if (upper.endsWith("COPPER_DOOR")) {
            return "COPPER_DOOR";
        }
        if (upper.endsWith("COPPER_TRAPDOOR")) {
            return "COPPER_TRAPDOOR";
        }
        if (upper.endsWith("COPPER_BULB")) {
            return "COPPER_BULB";
        }
        if (upper.contains("ANVIL")) {
            return "ANVIL";
        }
        if (upper.contains("CAULDRON")) {
            return "CAULDRON";
        }
        if (upper.contains("FURNACE")) {
            return "FURNACE";
        }
        return null;
    }

    public static boolean isCompatibleMaterial(String savedName, String currentName) {
        if (currentName == null || currentName.isBlank() || isExcludedMaterialName(currentName)) {
            return false;
        }
        if (savedName == null || savedName.isBlank()) {
            return true;
        }
        String savedUpper = savedName.toUpperCase(Locale.ROOT);
        String currentUpper = currentName.toUpperCase(Locale.ROOT);
        if (savedUpper.equals(currentUpper)) {
            return true;
        }
        String family1 = materialFamily(savedUpper);
        String family2 = materialFamily(currentUpper);
        return family1 != null && family1.equals(family2);
    }

    public static boolean isExcludedMaterialName(String materialName) {
        if (materialName == null || materialName.isBlank()) {
            return true;
        }
        String upper = materialName.toUpperCase(Locale.ROOT);
        if (EXCLUDED_EXACT.contains(upper)) {
            return true;
        }
        return upper.endsWith("_SIGN")
                || upper.endsWith("_HANGING_SIGN")
                || upper.startsWith("POTTED_")
                || upper.endsWith("_CANDLE")
                || upper.endsWith("_CANDLE_CAKE")
                || upper.endsWith("COPPER_GOLEM_STATUE")
                || upper.endsWith("_SHELF");
    }
}
