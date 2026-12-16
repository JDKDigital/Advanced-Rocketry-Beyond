package advRocketry.space;

import advRocketry.testing.GameTest;
import advRocketry.testing.GameTestHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;

@GameTestHolder("plant_review")
public final class FallenHabitatTests {
    @GameTest(template = "empty")
    public static void fallenLogsSupportGrowthWithoutReplacingObstacles(GameTestHelper h) {
        var level = h.getLevel();
        BlockPos base = h.absolutePos(new BlockPos(10, 5, 10));
        int fungi = 0, wetPlants = 0, dryPlants = 0;
        for (int seed = 0; seed < 24; seed++) {
            boolean wet = seed % 2 == 0;
            for (BlockPos p : BlockPos.betweenClosed(base.offset(-8, -1, -8), base.offset(8, 1, 8)))
                level.setBlock(
                        p,
                        p.getY() == base.getY() - 1 ? Blocks.DIRT.defaultBlockState() : Blocks.AIR.defaultBlockState(),
                        2);
            // Water beyond either side of every possible trunk orientation.
            if (wet)
                for (int a = -6; a <= 6; a++)
                    for (int side : new int[] {-3, 3}) {
                        if (a == 0) continue;
                        level.setBlock(base.offset(a, -1, side), Blocks.WATER.defaultBlockState(), 2);
                        level.setBlock(base.offset(side, -1, a), Blocks.WATER.defaultBlockState(), 2);
                    }
            BlockPos obstacle = base.offset(2, 0, 2);
            level.setBlock(obstacle, Blocks.DIAMOND_BLOCK.defaultBlockState(), 2);
            h.assertTrue(PlanetVegetation.fallenTree(level, base, RandomSource.create(seed), wet), "Log failed");
            h.assertTrue(level.getBlockState(obstacle).is(Blocks.DIAMOND_BLOCK), "Obstacle replaced");
            for (BlockPos p : BlockPos.betweenClosed(base.offset(-8, 0, -8), base.offset(8, 0, 8))) {
                var state = level.getBlockState(p);
                if (state.getBlock() instanceof HabitatPlantBlock) {
                    h.assertTrue(state.canSurvive(level, p), "Unsupported growth");
                    if (state.is(BiomeMaterials.block("shelf_fungus"))) fungi++;
                    else if (state.is(BiomeMaterials.block("jointed_reeds"))
                            || state.is(BiomeMaterials.block("marsh_sedge"))) wetPlants++;
                    else dryPlants++;
                }
            }
        }
        h.assertTrue(fungi > 0 && wetPlants > 0 && dryPlants > 0, "Missing habitat details");
        h.succeed();
    }
}
