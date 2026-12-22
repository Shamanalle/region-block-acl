package com.kasper.regionblockacl.acl;

import com.kasper.regionblockacl.common.canonical.BlockCanonicalizer;
import com.kasper.regionblockacl.common.model.BlockCoord;
import com.kasper.regionblockacl.platform.VersionCompat;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiPredicate;
import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.Bisected;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Directional;
import org.bukkit.block.data.FaceAttachable;
import org.bukkit.block.data.type.Bed;
import org.bukkit.block.data.type.Bell;
import org.bukkit.block.data.type.Chest;
import org.bukkit.block.data.type.Door;
import org.bukkit.block.data.type.HangingSign;
import org.bukkit.block.data.type.Sign;
import org.bukkit.block.data.type.TripwireHook;
import org.bukkit.block.data.type.WallHangingSign;
import org.bukkit.block.data.type.WallSign;

/**
 * Bukkit-side adapter for deterministic 1-to-1 physical block canonicalization, multi-block expansion,
 * and supporting-block attachment checks.
 */
public final class BukkitBlockCanonicalizer {

    public static final BlockFace[] HORIZONTAL_FACES = {
            BlockFace.NORTH, BlockFace.EAST, BlockFace.SOUTH, BlockFace.WEST
    };

    public static final BlockFace[] ALL_FACES = {
            BlockFace.UP, BlockFace.DOWN, BlockFace.NORTH, BlockFace.EAST, BlockFace.SOUTH, BlockFace.WEST
    };

    private BukkitBlockCanonicalizer() {
    }

    public static BlockCoord toCoord(Block block) {
        return BlockCoord.of(block.getWorld().getName(), block.getX(), block.getY(), block.getZ());
    }

    public static boolean isChestMaterial(Material type) {
        return type == Material.CHEST || type == Material.TRAPPED_CHEST || VersionCompat.isCopperChest(type);
    }

    public static boolean canChestsMerge(Material a, Material b) {
        if (a == null || b == null) {
            return false;
        }
        if (a == Material.CHEST || a == Material.TRAPPED_CHEST) {
            return a == b;
        }
        return VersionCompat.isCopperChest(a) && VersionCompat.isCopperChest(b);
    }

    public static boolean canDoorsPair(Material a, Material b) {
        if (a == null || b == null) {
            return false;
        }
        return a == b || BlockCanonicalizer.canDoorsPair(a.name(), b.name());
    }

    public static BlockFace rotateClockWise(BlockFace face) {
        return switch (face) {
            case NORTH -> BlockFace.EAST;
            case EAST -> BlockFace.SOUTH;
            case SOUTH -> BlockFace.WEST;
            case WEST -> BlockFace.NORTH;
            default -> face;
        };
    }

    public static BlockFace rotateCounterClockWise(BlockFace face) {
        return switch (face) {
            case NORTH -> BlockFace.WEST;
            case WEST -> BlockFace.SOUTH;
            case SOUTH -> BlockFace.EAST;
            case EAST -> BlockFace.NORTH;
            default -> face;
        };
    }

    public static Block resolveBisectedBottom(Block block) {
        if (block == null) {
            return null;
        }
        BlockData data = block.getBlockData();
        if (data instanceof Bisected bisected && bisected.getHalf() == Bisected.Half.TOP) {
            Block below = block.getRelative(BlockFace.DOWN);
            if (canDoorsPair(block.getType(), below.getType())) {
                return below;
            }
        }
        return block;
    }

    public static Block findDoubleDoorPartner(
            Block bottomDoor,
            Door door,
            BiPredicate<Block, Block> sameRegionContext
    ) {
        if (bottomDoor == null || door == null || door.getHalf() != Bisected.Half.BOTTOM) {
            return null;
        }
        BlockFace facing = door.getFacing();
        if (facing.getModY() != 0 || (facing.getModX() == 0 && facing.getModZ() == 0)) {
            return null;
        }
        BlockFace partnerDir = door.getHinge() == Door.Hinge.LEFT
                ? rotateClockWise(facing)
                : rotateCounterClockWise(facing);
        int nx = bottomDoor.getX() + partnerDir.getModX();
        int nz = bottomDoor.getZ() + partnerDir.getModZ();
        if (!bottomDoor.getWorld().isChunkLoaded(nx >> 4, nz >> 4)) {
            return null;
        }
        Door.Hinge expectedHinge = door.getHinge() == Door.Hinge.LEFT
                ? Door.Hinge.RIGHT
                : Door.Hinge.LEFT;
        Block neighbor = bottomDoor.getRelative(partnerDir);
        if (canDoorsPair(bottomDoor.getType(), neighbor.getType())
                && neighbor.getBlockData() instanceof Door neighborDoor
                && neighborDoor.getHalf() == Bisected.Half.BOTTOM
                && neighborDoor.getFacing() == facing
                && neighborDoor.getHinge() == expectedHinge
                && (sameRegionContext == null || sameRegionContext.test(bottomDoor, neighbor))) {
            return neighbor;
        }
        return null;
    }

    public static Block findDoubleChestPartner(Block block, Chest chest) {
        if (block == null || chest == null || chest.getType() == Chest.Type.SINGLE) {
            return null;
        }
        Chest.Type targetType = chest.getType() == Chest.Type.LEFT ? Chest.Type.RIGHT : Chest.Type.LEFT;
        BlockFace facing = chest.getFacing();
        for (BlockFace face : HORIZONTAL_FACES) {
            if (face == facing || face == facing.getOppositeFace()) {
                continue;
            }
            int nx = block.getX() + face.getModX();
            int nz = block.getZ() + face.getModZ();
            if (!block.getWorld().isChunkLoaded(nx >> 4, nz >> 4)) {
                continue;
            }
            Block neighbor = block.getRelative(face);
            if (canChestsMerge(block.getType(), neighbor.getType())
                    && neighbor.getBlockData() instanceof Chest neighborChest
                    && neighborChest.getFacing() == facing
                    && neighborChest.getType() == targetType) {
                return neighbor;
            }
        }
        return null;
    }

    public static Block canonicalize(Block rawBlock, BiPredicate<Block, Block> sameRegionContext) {
        if (rawBlock == null) {
            return null;
        }
        Block block = resolveBisectedBottom(rawBlock);
        BlockData data = block.getBlockData();

        if (data instanceof Door door && door.getHalf() == Bisected.Half.BOTTOM) {
            Block partner = findDoubleDoorPartner(block, door, sameRegionContext);
            if (partner != null && isPreferredAnchor(partner, block)) {
                return partner;
            }
            return block;
        }

        if (data instanceof Bed bed && bed.getPart() == Bed.Part.HEAD) {
            Block foot = block.getRelative(bed.getFacing().getOppositeFace());
            if (foot.getBlockData() instanceof Bed) {
                return foot;
            }
        }

        if (data instanceof Chest chest && chest.getType() != Chest.Type.SINGLE) {
            Block partner = findDoubleChestPartner(block, chest);
            if (partner != null && isPreferredAnchor(partner, block)) {
                return partner;
            }
        }

        return block;
    }

    public static List<Block> getPhysicalBlocks(Block rawBlock, BiPredicate<Block, Block> sameRegionContext) {
        Block canon = canonicalize(rawBlock, sameRegionContext);
        if (canon == null) {
            return List.of();
        }
        BlockData data = canon.getBlockData();
        if (data instanceof Door door && door.getHalf() == Bisected.Half.BOTTOM) {
            List<Block> parts = new ArrayList<>(4);
            parts.add(canon);
            Block canonTop = canon.getRelative(BlockFace.UP);
            if (canDoorsPair(canon.getType(), canonTop.getType())) {
                parts.add(canonTop);
            }
            Block partner = findDoubleDoorPartner(canon, door, sameRegionContext);
            if (partner != null) {
                parts.add(partner);
                Block partnerTop = partner.getRelative(BlockFace.UP);
                if (canDoorsPair(partner.getType(), partnerTop.getType())) {
                    parts.add(partnerTop);
                }
            }
            return parts;
        }
        if (data instanceof Bisected) {
            Block above = canon.getRelative(BlockFace.UP);
            if (above.getType() == canon.getType()) {
                return List.of(canon, above);
            }
        }
        if (data instanceof Bed bed) {
            Block head = canon.getRelative(bed.getFacing());
            if (head.getBlockData() instanceof Bed) {
                return List.of(canon, head);
            }
        }
        if (data instanceof Chest chest && chest.getType() != Chest.Type.SINGLE) {
            Block partner = findDoubleChestPartner(canon, chest);
            if (partner != null) {
                return List.of(canon, partner);
            }
        }
        return List.of(canon);
    }

    public static boolean isPreferredAnchor(Block candidate, Block current) {
        return BlockCanonicalizer.isPreferredAnchor(
                candidate.getX(), candidate.getZ(),
                current.getX(), current.getZ()
        );
    }

    /**
     * Checks whether {@code attached} physically relies on the neighboring block in direction
     * {@code fromSupportToAttached.getOppositeFace()}.
     */
    public static boolean isSupportedByFace(Block attached, BlockFace fromSupportToAttached) {
        if (attached == null || attached.getType().isAir()) {
            return false;
        }
        BlockFace supportDir = fromSupportToAttached.getOppositeFace();
        Material type = attached.getType();
        BlockData data = attached.getBlockData();

        if (data instanceof FaceAttachable fa) {
            return switch (fa.getAttachedFace()) {
                case FLOOR -> supportDir == BlockFace.DOWN;
                case CEILING -> supportDir == BlockFace.UP;
                case WALL -> (data instanceof Directional dir) && supportDir == dir.getFacing().getOppositeFace();
            };
        }
        if (data instanceof Bell bell) {
            return switch (bell.getAttachment()) {
                case FLOOR -> supportDir == BlockFace.DOWN;
                case CEILING -> supportDir == BlockFace.UP;
                case SINGLE_WALL -> supportDir == bell.getFacing();
                case DOUBLE_WALL -> supportDir == bell.getFacing() || supportDir == bell.getFacing().getOppositeFace();
            };
        }
        if (data instanceof TripwireHook hook) {
            return supportDir == hook.getFacing().getOppositeFace();
        }
        if (data instanceof WallSign ws) {
            return supportDir == ws.getFacing().getOppositeFace();
        }
        if (data instanceof WallHangingSign whs) {
            return supportDir == rotateClockWise(whs.getFacing())
                    || supportDir == rotateCounterClockWise(whs.getFacing());
        }
        if (data instanceof HangingSign) {
            return supportDir == BlockFace.UP;
        }
        if (data instanceof Sign || data instanceof Door) {
            return supportDir == BlockFace.DOWN;
        }
        if (Tag.PRESSURE_PLATES.isTagged(type)
                || Tag.ANVIL.isTagged(type)
                || Tag.FLOWER_POTS.isTagged(type)
                || Tag.CANDLES.isTagged(type)
                || Tag.CANDLE_CAKES.isTagged(type)
                || type == Material.TRIPWIRE
                || type == Material.REDSTONE_WIRE
                || type == Material.REPEATER
                || type == Material.COMPARATOR
                || type == Material.DAYLIGHT_DETECTOR
                || type == Material.CAKE
                || type == Material.DRAGON_EGG) {
            return supportDir == BlockFace.DOWN;
        }
        return false;
    }
}
