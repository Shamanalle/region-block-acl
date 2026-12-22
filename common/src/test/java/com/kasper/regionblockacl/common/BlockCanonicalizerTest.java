package com.kasper.regionblockacl.common;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.kasper.regionblockacl.common.canonical.BlockCanonicalizer;
import com.kasper.regionblockacl.common.canonical.BlockCanonicalizer.BedPart;
import com.kasper.regionblockacl.common.canonical.BlockCanonicalizer.CardinalFacing;
import com.kasper.regionblockacl.common.canonical.BlockCanonicalizer.ChestHalf;
import com.kasper.regionblockacl.common.canonical.BlockCanonicalizer.HingeSide;
import com.kasper.regionblockacl.common.canonical.BlockCanonicalizer.VerticalHalf;
import com.kasper.regionblockacl.common.model.BlockCoord;
import com.kasper.regionblockacl.common.policy.WorldRegionPolicy;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

@DisplayName("BlockCanonicalizer & WorldRegionPolicy")
final class BlockCanonicalizerTest {

    private static final List<String> COPPER_CHEST_VARIANTS = List.of(
            "COPPER_CHEST",
            "EXPOSED_COPPER_CHEST",
            "WEATHERED_COPPER_CHEST",
            "OXIDIZED_COPPER_CHEST",
            "WAXED_COPPER_CHEST",
            "WAXED_EXPOSED_COPPER_CHEST",
            "WAXED_WEATHERED_COPPER_CHEST",
            "WAXED_OXIDIZED_COPPER_CHEST"
    );

    private static final List<String> COPPER_DOOR_VARIANTS = List.of(
            "COPPER_DOOR",
            "EXPOSED_COPPER_DOOR",
            "WEATHERED_COPPER_DOOR",
            "OXIDIZED_COPPER_DOOR",
            "WAXED_COPPER_DOOR",
            "WAXED_EXPOSED_COPPER_DOOR",
            "WAXED_WEATHERED_COPPER_DOOR",
            "WAXED_OXIDIZED_COPPER_DOOR"
    );

    private static final List<String> COPPER_TRAPDOOR_VARIANTS = List.of(
            "COPPER_TRAPDOOR",
            "EXPOSED_COPPER_TRAPDOOR",
            "WEATHERED_COPPER_TRAPDOOR",
            "OXIDIZED_COPPER_TRAPDOOR",
            "WAXED_COPPER_TRAPDOOR",
            "WAXED_EXPOSED_COPPER_TRAPDOOR",
            "WAXED_WEATHERED_COPPER_TRAPDOOR",
            "WAXED_OXIDIZED_COPPER_TRAPDOOR"
    );

    private static final List<String> COPPER_BULB_VARIANTS = List.of(
            "COPPER_BULB",
            "EXPOSED_COPPER_BULB",
            "WEATHERED_COPPER_BULB",
            "OXIDIZED_COPPER_BULB",
            "WAXED_COPPER_BULB",
            "WAXED_EXPOSED_COPPER_BULB",
            "WAXED_WEATHERED_COPPER_BULB",
            "WAXED_OXIDIZED_COPPER_BULB"
    );

    @Nested
    @DisplayName("Anchor tie-breaking and CardinalFacing geometry")
    final class GeometryTests {

        @Test
        void preferredAnchorChoosesSmallerXThenSmallerZ() {
            assertTrue(BlockCanonicalizer.isPreferredAnchor(9, 100, 10, -50));
            assertFalse(BlockCanonicalizer.isPreferredAnchor(10, -50, 9, 100));
            assertTrue(BlockCanonicalizer.isPreferredAnchor(10, 4, 10, 5));
            assertFalse(BlockCanonicalizer.isPreferredAnchor(10, 5, 10, 4));
            assertFalse(BlockCanonicalizer.isPreferredAnchor(10, 5, 10, 5));

            BlockCoord west = BlockCoord.of("World", -15, 64, 20);
            BlockCoord east = BlockCoord.of("world", -14, 64, 20);
            assertTrue(BlockCanonicalizer.isPreferredAnchor(west, east));
            assertFalse(BlockCanonicalizer.isPreferredAnchor(east, west));
        }

        @Test
        void cardinalRotationsAndOppositesAreConsistent() {
            assertEquals(CardinalFacing.SOUTH, CardinalFacing.NORTH.opposite());
            assertEquals(CardinalFacing.WEST, CardinalFacing.EAST.opposite());
            assertEquals(CardinalFacing.NORTH, CardinalFacing.SOUTH.opposite());
            assertEquals(CardinalFacing.EAST, CardinalFacing.WEST.opposite());

            assertEquals(CardinalFacing.EAST, CardinalFacing.NORTH.rotateClockWise());
            assertEquals(CardinalFacing.SOUTH, CardinalFacing.EAST.rotateClockWise());
            assertEquals(CardinalFacing.WEST, CardinalFacing.SOUTH.rotateClockWise());
            assertEquals(CardinalFacing.NORTH, CardinalFacing.WEST.rotateClockWise());

            assertEquals(CardinalFacing.WEST, CardinalFacing.NORTH.rotateCounterClockWise());
            assertEquals(CardinalFacing.SOUTH, CardinalFacing.WEST.rotateCounterClockWise());
            assertEquals(CardinalFacing.EAST, CardinalFacing.SOUTH.rotateCounterClockWise());
            assertEquals(CardinalFacing.NORTH, CardinalFacing.EAST.rotateCounterClockWise());

            assertArrayEquals(
                    new CardinalFacing[]{CardinalFacing.EAST, CardinalFacing.WEST},
                    BlockCanonicalizer.perpendicularFacings(CardinalFacing.NORTH)
            );
            assertArrayEquals(
                    new CardinalFacing[]{CardinalFacing.SOUTH, CardinalFacing.NORTH},
                    BlockCanonicalizer.perpendicularFacings(CardinalFacing.EAST)
            );
        }

        @Test
        void blockCoordNormalizationSerializationAndOrdering() {
            BlockCoord c1 = BlockCoord.of("Survival_Main", -42, -64, 108);
            assertEquals("survival_main", c1.world());
            assertEquals("-42_-64_108", c1.serializeKey());
            assertEquals("-42, -64, 108", c1.coordsLabel());
            assertEquals(c1, BlockCoord.parseKey("SURVIVAL_MAIN", "-42_-64_108"));

            assertNull(BlockCoord.parseKey("world", null));
            assertNull(BlockCoord.parseKey("world", ""));
            assertNull(BlockCoord.parseKey("world", "10_20"));
            assertNull(BlockCoord.parseKey("world", "10_abc_30"));
            assertNull(BlockCoord.parseKey(" ", "10_20_30"));
            assertThrows(IllegalArgumentException.class, () -> BlockCoord.of("   ", 0, 0, 0));

            BlockCoord a = BlockCoord.of("alpha", 0, 64, 0);
            BlockCoord b = BlockCoord.of("beta", -100, 0, -100);
            BlockCoord c = BlockCoord.of("alpha", 0, 65, -10);
            BlockCoord d = BlockCoord.of("alpha", 0, 65, -9);
            assertTrue(a.compareTo(b) < 0);
            assertTrue(a.compareTo(c) < 0);
            assertTrue(c.compareTo(d) < 0);
        }
    }

    @Nested
    @DisplayName("Double chests and Copper Chests")
    final class DoubleChestTests {

        @Test
        void doubleChestHalvesCanonicalizeToSingleAnchorOnXAndZAxes() {
            BlockCoord westHalf = BlockCoord.of("world", 10, 64, 20);
            BlockCoord eastHalf = BlockCoord.of("world", 11, 64, 20);

            assertEquals(westHalf, BlockCanonicalizer.canonicalizeDoubleChest(
                    westHalf, ChestHalf.RIGHT, CardinalFacing.NORTH, eastHalf));
            assertEquals(westHalf, BlockCanonicalizer.canonicalizeDoubleChest(
                    eastHalf, ChestHalf.LEFT, CardinalFacing.NORTH, westHalf));

            BlockCoord northHalf = BlockCoord.of("world", -5, 70, -10);
            BlockCoord southHalf = BlockCoord.of("world", -5, 70, -9);

            assertEquals(northHalf, BlockCanonicalizer.canonicalizeDoubleChest(
                    northHalf, ChestHalf.LEFT, CardinalFacing.EAST, southHalf));
            assertEquals(northHalf, BlockCanonicalizer.canonicalizeDoubleChest(
                    southHalf, ChestHalf.RIGHT, CardinalFacing.EAST, northHalf));
        }

        @Test
        void singleChestAndNullPartnerStayAtOwnCoordinate() {
            BlockCoord single = BlockCoord.of("world", 30, 64, -12);
            assertEquals(single, BlockCanonicalizer.canonicalizeDoubleChest(
                    single, ChestHalf.SINGLE, CardinalFacing.SOUTH, BlockCoord.of("world", 29, 64, -12)));
            assertEquals(single, BlockCanonicalizer.canonicalizeDoubleChest(
                    single, ChestHalf.LEFT, CardinalFacing.SOUTH, null));

            assertEquals(ChestHalf.RIGHT, ChestHalf.LEFT.opposite());
            assertEquals(ChestHalf.LEFT, ChestHalf.RIGHT.opposite());
            assertEquals(ChestHalf.SINGLE, ChestHalf.SINGLE.opposite());
        }

        @Test
        void normalTrappedAndCopperChestMergeRules() {
            assertTrue(BlockCanonicalizer.isChestMaterialName("CHEST"));
            assertTrue(BlockCanonicalizer.isChestMaterialName("trapped_chest"));
            assertFalse(BlockCanonicalizer.isChestMaterialName("ENDER_CHEST"));
            assertFalse(BlockCanonicalizer.isChestMaterialName("BARREL"));
            assertFalse(BlockCanonicalizer.isChestMaterialName(""));
            assertFalse(BlockCanonicalizer.isChestMaterialName(null));

            assertTrue(BlockCanonicalizer.canChestsMerge("CHEST", "chest"));
            assertTrue(BlockCanonicalizer.canChestsMerge("TRAPPED_CHEST", "TRAPPED_CHEST"));
            assertFalse(BlockCanonicalizer.canChestsMerge("CHEST", "TRAPPED_CHEST"));
            assertFalse(BlockCanonicalizer.canChestsMerge("TRAPPED_CHEST", "CHEST"));
            assertFalse(BlockCanonicalizer.canChestsMerge(null, "CHEST"));
            assertFalse(BlockCanonicalizer.canChestsMerge("CHEST", "  "));

            for (String a : COPPER_CHEST_VARIANTS) {
                assertTrue(BlockCanonicalizer.isCopperChestName(a), "Expected copper chest: " + a);
                assertTrue(BlockCanonicalizer.isChestMaterialName(a), "Expected chest material: " + a);
                assertFalse(BlockCanonicalizer.canChestsMerge(a, "CHEST"));
                assertFalse(BlockCanonicalizer.canChestsMerge(a, "TRAPPED_CHEST"));
                for (String b : COPPER_CHEST_VARIANTS) {
                    assertTrue(BlockCanonicalizer.canChestsMerge(a, b),
                            "Copper chests must merge across oxidation/wax states: " + a + " + " + b);
                }
            }
        }
    }

    @Nested
    @DisplayName("Double doors and Copper Doors")
    final class DoubleDoorTests {

        @ParameterizedTest
        @EnumSource(CardinalFacing.class)
        void allFourPhysicalBlocksOfDoubleDoorCanonicalizeToSingleBottomAnchor(CardinalFacing facing) {
            BlockCoord leftBottom = BlockCoord.of("world", 100, 64, 200);
            BlockCoord leftTop = leftBottom.offset(0, 1, 0);

            CardinalFacing partnerDir = BlockCanonicalizer.doubleDoorPartnerDirection(facing, HingeSide.LEFT);
            BlockCoord rightBottom = leftBottom.offset(partnerDir.dx(), 0, partnerDir.dz());
            BlockCoord rightTop = rightBottom.offset(0, 1, 0);

            // Reverse direction from RIGHT hinge must point straight back to leftBottom
            CardinalFacing backDir = BlockCanonicalizer.doubleDoorPartnerDirection(facing, HingeSide.RIGHT);
            assertEquals(leftBottom, rightBottom.offset(backDir.dx(), 0, backDir.dz()));

            BlockCoord expectedAnchor = BlockCanonicalizer.isPreferredAnchor(rightBottom, leftBottom)
                    ? rightBottom
                    : leftBottom;

            assertEquals(expectedAnchor, BlockCanonicalizer.canonicalizeDoubleDoor(
                    leftBottom, VerticalHalf.BOTTOM, facing, HingeSide.LEFT, true, true));
            assertEquals(expectedAnchor, BlockCanonicalizer.canonicalizeDoubleDoor(
                    leftTop, VerticalHalf.TOP, facing, HingeSide.LEFT, true, true));
            assertEquals(expectedAnchor, BlockCanonicalizer.canonicalizeDoubleDoor(
                    rightBottom, VerticalHalf.BOTTOM, facing, HingeSide.RIGHT, true, true));
            assertEquals(expectedAnchor, BlockCanonicalizer.canonicalizeDoubleDoor(
                    rightTop, VerticalHalf.TOP, facing, HingeSide.RIGHT, true, true));
        }

        @Test
        void singleDoorAndCrossRegionDoorDoNotMergeWithNeighbor() {
            BlockCoord leftBottom = BlockCoord.of("world", 10, 64, 10);
            BlockCoord leftTop = leftBottom.offset(0, 1, 0);
            BlockCoord rightBottom = BlockCoord.of("world", 11, 64, 10);
            BlockCoord rightTop = rightBottom.offset(0, 1, 0);

            // Single door (no partner): top and bottom collapse to own bottom
            assertEquals(leftBottom, BlockCanonicalizer.canonicalizeDoubleDoor(
                    leftTop, VerticalHalf.TOP, CardinalFacing.NORTH, HingeSide.LEFT, false, true));
            assertEquals(rightBottom, BlockCanonicalizer.canonicalizeDoubleDoor(
                    rightTop, VerticalHalf.TOP, CardinalFacing.NORTH, HingeSide.RIGHT, false, true));

            // Partner exists physically, but belongs to a different region context -> must NOT merge
            assertEquals(leftBottom, BlockCanonicalizer.canonicalizeDoubleDoor(
                    leftBottom, VerticalHalf.BOTTOM, CardinalFacing.NORTH, HingeSide.LEFT, true, false));
            assertEquals(rightBottom, BlockCanonicalizer.canonicalizeDoubleDoor(
                    rightBottom, VerticalHalf.BOTTOM, CardinalFacing.NORTH, HingeSide.RIGHT, true, false));
            assertEquals(rightBottom, BlockCanonicalizer.canonicalizeDoubleDoor(
                    rightTop, VerticalHalf.TOP, CardinalFacing.NORTH, HingeSide.RIGHT, true, false));

            assertEquals(HingeSide.RIGHT, HingeSide.LEFT.opposite());
            assertEquals(HingeSide.LEFT, HingeSide.RIGHT.opposite());
        }

        @Test
        void woodenAndCopperDoorPairingRules() {
            assertTrue(BlockCanonicalizer.canDoorsPair("OAK_DOOR", "oak_door"));
            assertTrue(BlockCanonicalizer.canDoorsPair("IRON_DOOR", "IRON_DOOR"));
            assertFalse(BlockCanonicalizer.canDoorsPair("OAK_DOOR", "SPRUCE_DOOR"));
            assertFalse(BlockCanonicalizer.canDoorsPair("OAK_DOOR", "COPPER_DOOR"));
            assertFalse(BlockCanonicalizer.canDoorsPair(null, "OAK_DOOR"));

            for (String a : COPPER_DOOR_VARIANTS) {
                assertTrue(BlockCanonicalizer.isCopperDoorName(a));
                assertFalse(BlockCanonicalizer.canDoorsPair(a, "OAK_DOOR"));
                for (String b : COPPER_DOOR_VARIANTS) {
                    assertTrue(BlockCanonicalizer.canDoorsPair(a, b),
                            "Copper doors must pair across oxidation/wax states: " + a + " + " + b);
                }
            }
        }
    }

    @Nested
    @DisplayName("Beds")
    final class BedTests {

        @ParameterizedTest
        @EnumSource(CardinalFacing.class)
        void bedHeadAndFootCanonicalizeToFootAcrossAllFourFacings(CardinalFacing facing) {
            BlockCoord foot = BlockCoord.of("world", 0, 64, 0);
            BlockCoord head = foot.offset(facing.dx(), 0, facing.dz());

            assertEquals(foot, BlockCanonicalizer.canonicalizeBed(foot, BedPart.FOOT, facing));
            assertEquals(foot, BlockCanonicalizer.canonicalizeBed(head, BedPart.HEAD, facing));
        }
    }

    @Nested
    @DisplayName("Material families, exclusions, and configurable blocked-materials")
    final class MaterialAndPolicyTests {

        @Test
        void materialFamiliesMatchAcrossStateChanges() {
            for (String variant : COPPER_CHEST_VARIANTS) {
                assertEquals("COPPER_CHEST", BlockCanonicalizer.materialFamily(variant));
                assertTrue(BlockCanonicalizer.isCompatibleMaterial("COPPER_CHEST", variant));
                assertTrue(BlockCanonicalizer.isCompatibleMaterial(variant, "WAXED_OXIDIZED_COPPER_CHEST"));
            }

            for (String variant : COPPER_DOOR_VARIANTS) {
                assertEquals("COPPER_DOOR", BlockCanonicalizer.materialFamily(variant));
                assertTrue(BlockCanonicalizer.isCompatibleMaterial("COPPER_DOOR", variant));
                assertTrue(BlockCanonicalizer.isCompatibleMaterial(variant, "WAXED_WEATHERED_COPPER_DOOR"));
            }

            for (String variant : COPPER_TRAPDOOR_VARIANTS) {
                assertTrue(BlockCanonicalizer.isCopperTrapdoorName(variant));
                assertEquals("COPPER_TRAPDOOR", BlockCanonicalizer.materialFamily(variant));
                assertTrue(BlockCanonicalizer.isCompatibleMaterial("COPPER_TRAPDOOR", variant));
                assertTrue(BlockCanonicalizer.isCompatibleMaterial(variant, "OXIDIZED_COPPER_TRAPDOOR"));
            }

            for (String variant : COPPER_BULB_VARIANTS) {
                assertTrue(BlockCanonicalizer.isCopperBulbName(variant));
                assertEquals("COPPER_BULB", BlockCanonicalizer.materialFamily(variant));
                assertTrue(BlockCanonicalizer.isCompatibleMaterial("COPPER_BULB", variant));
                assertTrue(BlockCanonicalizer.isCompatibleMaterial(variant, "WAXED_OXIDIZED_COPPER_BULB"));
            }

            assertEquals("ANVIL", BlockCanonicalizer.materialFamily("ANVIL"));
            assertEquals("ANVIL", BlockCanonicalizer.materialFamily("CHIPPED_ANVIL"));
            assertEquals("ANVIL", BlockCanonicalizer.materialFamily("DAMAGED_ANVIL"));
            assertTrue(BlockCanonicalizer.isCompatibleMaterial("ANVIL", "DAMAGED_ANVIL"));

            assertEquals("CAULDRON", BlockCanonicalizer.materialFamily("CAULDRON"));
            assertEquals("CAULDRON", BlockCanonicalizer.materialFamily("WATER_CAULDRON"));
            assertEquals("CAULDRON", BlockCanonicalizer.materialFamily("LAVA_CAULDRON"));
            assertEquals("CAULDRON", BlockCanonicalizer.materialFamily("POWDER_SNOW_CAULDRON"));
            assertTrue(BlockCanonicalizer.isCompatibleMaterial("CAULDRON", "WATER_CAULDRON"));

            assertEquals("FURNACE", BlockCanonicalizer.materialFamily("FURNACE"));
            assertEquals("FURNACE", BlockCanonicalizer.materialFamily("BLAST_FURNACE"));
            assertTrue(BlockCanonicalizer.isCompatibleMaterial("FURNACE", "BLAST_FURNACE"));

            assertNull(BlockCanonicalizer.materialFamily("BARREL"));
            assertNull(BlockCanonicalizer.materialFamily(null));
            assertNull(BlockCanonicalizer.materialFamily(" "));
            assertTrue(BlockCanonicalizer.isCompatibleMaterial("BARREL", "barrel"));
            assertFalse(BlockCanonicalizer.isCompatibleMaterial("CHEST", "BARREL"));
            assertFalse(BlockCanonicalizer.isCompatibleMaterial("COPPER_CHEST", "CHEST"));
            assertTrue(BlockCanonicalizer.isCompatibleMaterial(null, "LECTERN"));
            assertFalse(BlockCanonicalizer.isCompatibleMaterial("CHEST", "TNT"));
            assertFalse(BlockCanonicalizer.isCompatibleMaterial(null, "AIR"));
        }

        @ParameterizedTest
        @ValueSource(strings = {
                "AIR", "CAVE_AIR", "VOID_AIR", "TNT", "BEDROCK", "BARRIER",
                "COMMAND_BLOCK", "REPEATING_COMMAND_BLOCK", "CHAIN_COMMAND_BLOCK",
                "SPAWNER", "VAULT", "TRIAL_SPAWNER", "RESPAWN_ANCHOR", "REPEATER",
                "COMPARATOR", "DAYLIGHT_DETECTOR", "CAKE", "DRAGON_EGG",
                "DECORATED_POT", "CHISELED_BOOKSHELF", "FLOWER_POT", "CANDLE", "CANDLE_CAKE",
                "OAK_SIGN", "SPRUCE_WALL_HANGING_SIGN", "POTTED_POPPY",
                "RED_CANDLE", "BLUE_CANDLE_CAKE", "COPPER_GOLEM_STATUE",
                "WAXED_EXPOSED_COPPER_GOLEM_STATUE", "OAK_SHELF", "BAMBOO_SHELF"
        })
        void excludedMaterialsAreRejected(String material) {
            assertTrue(BlockCanonicalizer.isExcludedMaterialName(material), "Should be excluded: " + material);
        }

        @ParameterizedTest
        @ValueSource(strings = {
                "CHEST", "TRAPPED_CHEST", "COPPER_CHEST", "WAXED_OXIDIZED_COPPER_CHEST",
                "BARREL", "SHULKER_BOX", "CYAN_SHULKER_BOX", "LECTERN",
                "OAK_DOOR", "COPPER_DOOR", "OAK_TRAPDOOR", "EXPOSED_COPPER_TRAPDOOR",
                "OAK_FENCE_GATE", "LEVER", "STONE_BUTTON", "OAK_PRESSURE_PLATE",
                "RED_BED", "ANVIL", "FURNACE", "CRAFTING_TABLE", "BREWING_STAND"
        })
        void interactiveConfigurableMaterialsAreNotExcluded(String material) {
            assertFalse(BlockCanonicalizer.isExcludedMaterialName(material), "Should NOT be excluded: " + material);
        }

        @Test
        void configurableBlockedMaterialsWorldsAndRegionsInWorldRegionPolicy() {
            WorldRegionPolicy defaults = WorldRegionPolicy.defaults();
            assertTrue(defaults.isWorldAllowed("world"));
            assertTrue(defaults.isRegionBlocked("__global__"));
            assertTrue(defaults.isRegionBlocked("__GLOBAL__"));
            assertFalse(defaults.isRegionBlocked("my_home"));
            assertFalse(defaults.isMaterialBlocked("BEACON"));
            assertTrue(defaults.isBedAllowedInEnvironment(true));
            assertFalse(defaults.isBedAllowedInEnvironment(false));

            WorldRegionPolicy custom = new WorldRegionPolicy(
                    List.of("Survival", "Market"),
                    List.of("market"),
                    List.of("spawn_hub"),
                    List.of("beacon", "ENDER_CHEST", "hopper"),
                    false
            );

            // Blocked worlds take precedence over allowed worlds
            assertTrue(custom.isWorldAllowed("survival"));
            assertFalse(custom.isWorldAllowed("market"));
            assertFalse(custom.isWorldAllowed("world_nether"));
            assertFalse(custom.isWorldAllowed(null));
            assertFalse(custom.isWorldAllowed("  "));

            // __global__ is always blocked even if omitted from custom blockedRegions list
            assertTrue(custom.isRegionBlocked("__global__"));
            assertTrue(custom.isRegionBlocked("SPAWN_HUB"));
            assertTrue(custom.isRegionBlocked(""));
            assertFalse(custom.isRegionBlocked("player_plot"));

            // Configurable blocked-materials is case-insensitive
            assertTrue(custom.isMaterialBlocked("BEACON"));
            assertTrue(custom.isMaterialBlocked("ender_chest"));
            assertTrue(custom.isMaterialBlocked("HOPPER"));
            assertTrue(custom.isMaterialBlocked(null));
            assertFalse(custom.isMaterialBlocked("CHEST"));
            assertEquals(Set.of("BEACON", "ENDER_CHEST", "HOPPER"), custom.blockedMaterials());

            // allowBedsOnlyInNormalWorld = false allows beds in Nether/End
            assertTrue(custom.isBedAllowedInEnvironment(true));
            assertTrue(custom.isBedAllowedInEnvironment(false));
        }
    }
}
