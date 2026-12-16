package advRocketry.space;

import advRocketry.testing.GameTest;
import advRocketry.testing.GameTestHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;

@GameTestHolder("plant_review")
public final class ShorelineTests {
    @GameTest(template = "empty")
    public static void litterTracksWaterAndProtectsOccupiedBlocks(GameTestHelper h) {
        var level = h.getLevel();
        var biomes = level.registryAccess().lookupOrThrow(Registries.BIOME);
        var river = biomes.getOrThrow(ResourceKey.create(Registries.BIOME, BiomeMaterials.id("alien_river")));
        var chunk = level.getChunk(100, 100);
        chunk.fillBiomesFromNoise((x, y, z, sampler) -> river, null);
        BlockPos origin = new BlockPos(1608, 200, 1608);
        int plants = 0;
        for (int seed = 0; seed < 16; seed++) {
            for (BlockPos p : BlockPos.betweenClosed(origin.offset(-4, -1, -4), origin.offset(4, 1, 4)))
                level.setBlock(
                        p, p.getY() == 199 ? Blocks.DIRT.defaultBlockState() : Blocks.AIR.defaultBlockState(), 2);
            h.assertTrue(
                    !PlanetVegetation.shorelineLitter(level, origin, RandomSource.create(seed)), "Dry bank accepted");
            for (int dx = -3; dx <= 3; dx++)
                level.setBlock(origin.offset(dx, -1, 1), Blocks.WATER.defaultBlockState(), 2);
            BlockPos obstacle = origin.west();
            level.setBlock(obstacle, Blocks.DIAMOND_BLOCK.defaultBlockState(), 2);
            h.assertTrue(
                    PlanetVegetation.shorelineLitter(level, origin, RandomSource.create(seed)), "Wet bank refused");
            h.assertTrue(level.getBlockState(obstacle).is(Blocks.DIAMOND_BLOCK), "Obstacle replaced");
            for (int dx = -3; dx <= 3; dx++) {
                h.assertTrue(level.getBlockState(origin.offset(dx, -1, 1)).is(Blocks.WATER), "Water replaced");
                var state = level.getBlockState(origin.offset(dx, 0, 0));
                if (state.getBlock() instanceof HabitatPlantBlock) {
                    plants++;
                    h.assertTrue(
                            Math.abs(dx) <= 2 && state.canSurvive(level, origin.offset(dx, 0, 0)), "Invalid litter");
                }
            }
        }
        h.assertTrue(plants > 16, "No drift line formed");
        h.succeed();
    }
}
