package advRocketry.space;

import advRocketry.testing.GameTest;
import advRocketry.testing.GameTestHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.BoneMealItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BonemealSource;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

@GameTestHolder("plant_review")
public final class PlantPropagationTests {
    @GameTest(template = "empty")
    public static void datapackSubstratesExtendCultivationWithoutBypassingSupport(GameTestHelper h) {
        var level = h.getLevel();
        BlockPos origin = h.absolutePos(new BlockPos(4, 4, 4));
        String[] species = {"mineral_bloom", "vent_growth", "salt_shrub"};
        var supports = new Block[] {Blocks.DRIPSTONE_BLOCK, Blocks.NETHERRACK, Blocks.GRAVEL};
        for (int i = 0; i < species.length; i++) {
            for (BlockPos p : BlockPos.betweenClosed(origin.offset(-2, -2, -2), origin.offset(2, 2, 2)))
                level.setBlock(p, Blocks.STONE.defaultBlockState(), 2);
            var plant = (HabitatPlantBlock) BiomeMaterials.block(species[i]);
            var state = plant.defaultBlockState();
            level.setBlock(origin, state, 2);
            level.setBlock(origin.south(), Blocks.AIR.defaultBlockState(), 2);
            level.setBlock(origin.south().below(), supports[i].defaultBlockState(), 2);
            h.assertTrue(
                    plant.isValidBonemealTarget(level, origin, state, BonemealSource.INTERACTION),
                    "Datapack substrate rejected: " + species[i]);
            if (i == 0) {
                level.setBlock(origin.south().below(), Blocks.STONE_SLAB.defaultBlockState(), 2);
                h.assertTrue(
                        !plant.isValidBonemealTarget(level, origin, state, BonemealSource.INTERACTION),
                        "Tag bypassed sturdy support");
            }
        }
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void allSpeciesRenewOnlyIntoValidEmptyHabitat(GameTestHelper h) {
        var level = h.getLevel();
        BlockPos origin = h.absolutePos(new BlockPos(4, 4, 4));
        BiomeMaterials.PLANTS.forEach((name, habitat) -> {
            for (BlockPos p : BlockPos.betweenClosed(origin.offset(-2, -2, -2), origin.offset(2, 2, 2)))
                level.setBlock(p, Blocks.STONE.defaultBlockState(), 2);
            var plant = (HabitatPlantBlock) BiomeMaterials.block(name);
            Direction face =
                    habitat.equals("wall") ? Direction.EAST : habitat.equals("ceiling") ? Direction.DOWN : Direction.UP;
            var state = plant.defaultBlockState()
                    .setValue(BlockStateProperties.FACING, face)
                    .setValue(BlockStateProperties.WATERLOGGED, habitat.equals("aquatic"));
            BlockPos target = origin.south();
            var support =
                    switch (habitat) {
                        case "heat" -> BiomeMaterials.block("cooling_crust").defaultBlockState();
                        case "mineral" -> BiomeMaterials.block("mineral_crust").defaultBlockState();
                        case "shore" -> Blocks.SAND.defaultBlockState();
                        case "floating" -> Blocks.WATER.defaultBlockState();
                        default -> Blocks.DIRT.defaultBlockState();
                    };
            level.setBlock(origin.relative(face.getOpposite()), support, 2);
            level.setBlock(target.relative(face.getOpposite()), support, 2);
            level.setBlock(origin, state, 2);
            h.assertTrue(
                    !plant.isValidBonemealTarget(level, origin, state, BonemealSource.INTERACTION),
                    name + " grew into occupied blocks");
            var meal = new ItemStack(Items.BONE_MEAL, 2);
            h.assertTrue(!BoneMealItem.growCrop(meal, level, origin), name + " used bone meal in full habitat");
            h.assertTrue(meal.getCount() == 2, name + " wasted bone meal");
            level.setBlock(
                    target,
                    habitat.equals("aquatic") ? Blocks.WATER.defaultBlockState() : Blocks.AIR.defaultBlockState(),
                    2);
            h.assertTrue(
                    plant.isValidBonemealTarget(level, origin, state, BonemealSource.INTERACTION),
                    name + " refused valid habitat");
            h.assertTrue(BoneMealItem.growCrop(meal, level, origin), name + " rejected bone meal");
            h.assertTrue(meal.getCount() == 1, name + " incorrect bone meal cost");
            h.assertTrue(level.getBlockState(target).equals(state), name + " lost attachment or water");
            h.assertTrue(level.getBlockState(origin).equals(state), name + " consumed parent");
            h.assertTrue(
                    !plant.isValidBonemealTarget(level, origin, state, BonemealSource.INTERACTION),
                    name + " accepted full habitat");
            level.setBlock(target, Blocks.AIR.defaultBlockState(), 2);
            level.setBlock(target.relative(face.getOpposite()), Blocks.AIR.defaultBlockState(), 2);
            h.assertTrue(
                    !plant.isValidBonemealTarget(level, origin, state, BonemealSource.INTERACTION),
                    name + " accepted missing support");
            if (habitat.equals("heat") || habitat.equals("mineral") || habitat.equals("shore")) {
                level.setBlock(target.relative(face.getOpposite()), Blocks.STONE.defaultBlockState(), 2);
                h.assertTrue(
                        !plant.isValidBonemealTarget(level, origin, state, BonemealSource.INTERACTION),
                        name + " accepted barren stone");
            }
        });
        h.succeed();
    }
}
