package advRocketry.space;

import advRocketry.testing.GameTest;
import advRocketry.testing.GameTestHolder;
import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.NbtOps;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.DensityFunction;

@GameTestHolder("watershed_review")
public final class WatershedTests {
    @GameTest(template = "empty", timeoutTicks = 400)
    public static void woodlandTreesHaveConnectedWoodAndRespectObstacles(GameTestHelper h) {
        var level = h.getLevel();
        for (boolean roots : new boolean[] {false, true}) {
            BlockPos base = h.absolutePos(new BlockPos(roots ? 40 : 0, 12, 40));
            for (int x = -9; x <= 9; x++)
                for (int z = -9; z <= 9; z++) {
                    level.setBlockAndUpdate(base.offset(x, -1, z), Blocks.DIRT.defaultBlockState());
                    for (int y = 0; y < 24; y++)
                        level.setBlockAndUpdate(base.offset(x, y, z), Blocks.AIR.defaultBlockState());
                }
            level.setBlockAndUpdate(base.above(3), Blocks.DIAMOND_BLOCK.defaultBlockState());
            h.assertTrue(
                    !PlanetVegetation.woodlandTree(level, base, RandomSource.create(7), roots, false),
                    "Tree overwrote an obstacle");
            h.assertTrue(level.isEmptyBlock(base), "Failed tree left a partial trunk");
            level.setBlockAndUpdate(base.above(3), Blocks.AIR.defaultBlockState());
            h.assertTrue(
                    PlanetVegetation.woodlandTree(level, base, RandomSource.create(7), roots, false),
                    "Tree failed on clear soil");
            var logs = new HashSet<BlockPos>();
            int leaves = 0, hanging = 0;
            for (int x = -9; x <= 9; x++)
                for (int z = -9; z <= 9; z++)
                    for (int y = 0; y < 24; y++) {
                        BlockPos at = base.offset(x, y, z);
                        var state = level.getBlockState(at);
                        if (state.is(BlockTags.LOGS)) logs.add(at);
                        if (state.is(BlockTags.LEAVES)) leaves++;
                        if (state.is(BiomeMaterials.block("hanging_roots"))) hanging++;
                    }
            var reached = new HashSet<BlockPos>();
            var queue = new ArrayDeque<BlockPos>();
            queue.add(base);
            while (!queue.isEmpty()) {
                BlockPos at = queue.remove();
                if (!logs.contains(at) || !reached.add(at)) continue;
                for (Direction d : Direction.values()) queue.add(at.relative(d));
            }
            h.assertTrue(leaves > 35, "Tree crown is too sparse");
            if (roots) h.assertTrue(hanging > 0, "Rootwood has no attached hanging roots");
            h.assertTrue(reached.size() == logs.size(), "Disconnected branch or root");
        }
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 2400)
    public static void wetlandPoolsHaveWaterAndRaisedIslands(GameTestHelper h) {
        Planet p = new Planet(9832, "Wetland pools");
        p.gravity = 1.5f;
        p.biomes.add(BiomeMaterials.id("alien_forest"));
        p.structures = false;
        var level = PlanetRuntime.create(h.getLevel().getServer(), p);
        long seed = ((PlanetTerrain) level.getChunkSource().getGenerator()).terrainSeed();
        BlockPos pool = null;
        int pools = 0, islands = 0;
        for (int x = -1536; x <= 1536; x += 8)
            for (int z = -1536; z <= 1536; z += 8) {
                var sample = PlanetWatershed.sample(seed, p.gravity, x, z);
                double wet = PlanetWatershed.wetlandStrength(seed, 63, x, z, sample);
                h.assertTrue(wet >= 0 && wet <= 1, "Wetland blend outside bounds");
                if (sample.river()) h.assertTrue(wet == 0, "Wetland changed main channel");
                double original = PlanetLandforms.height(seed, "temperate", 63, false, x, z);
                if (original >= 79) h.assertTrue(wet == 0, "Wetland carved an upland");
                if (wet < .3) continue;
                double top = PlanetWatershed.height(seed, 63, p.gravity, x, z);
                if (top < 61.5 && top > 59) {
                    pools++;
                    if (pool == null) pool = new BlockPos(x, 62, z);
                }
                if (top >= 63 && top < 66) islands++;
            }
        h.assertTrue(pools > 10 && islands > 10, "Missing pool/island mosaic: " + pools + " / " + islands);
        level.getChunkAt(pool);
        h.assertTrue(level.getFluidState(pool).is(FluidTags.WATER), "Wetland pool is dry at " + pool);
        h.assertTrue(level.getFluidState(pool.above()).isEmpty(), "Pool spills above sea level");
        BlockPos chosen = pool;
        level.setChunkForced(chosen.getX() >> 4, chosen.getZ() >> 4, true);
        h.runAfterDelay(80, () -> {
            level.setChunkForced(chosen.getX() >> 4, chosen.getZ() >> 4, false);
            h.assertTrue(level.getFluidState(chosen).is(FluidTags.WATER), "Pool drained after fluid ticks");
            h.succeed();
        });
    }

    @GameTest(template = "empty")
    public static void gravityDeepensRiverBedsWithoutMovingNetwork(GameTestHelper h) {
        int rivers = 0, deeper = 0;
        long seed = 78123;
        for (int x = -1024; x < 1024; x += 16)
            for (int z = -1024; z < 1024; z += 16) {
                var low = PlanetWatershed.sample(seed, .25, x, z);
                var high = PlanetWatershed.sample(seed, 2.25, x, z);
                h.assertTrue(low.river() == high.river(), "Gravity moved the river network");
                if (!low.river() || PlanetLandforms.height(seed, "temperate", 63, false, x, z) < 65) continue;
                double a = PlanetWatershed.height(seed, 63, .25, x, z),
                        b = PlanetWatershed.height(seed, 63, 2.25, x, z);
                h.assertTrue(b <= a && a < 63, "Higher gravity raised a river bed or exposed it above water");
                if (a - b > .1) deeper++;
                rivers++;
            }
        h.assertTrue(rivers > 50 && deeper > 50, "Insufficient gravity-sensitive river samples");
        h.assertTrue(PlanetWatershed.incision(1000) == PlanetWatershed.incision(4), "Unbounded gravity erosion");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void watershedCodecAndWetlandCaveHabitats(GameTestHelper h) {
        Planet p = new Planet(9830, "Watershed");
        p.gravity = 2.25f;
        var registry = h.getLevel().registryAccess().lookupOrThrow(Registries.BIOME);
        var forest = registry.getOrThrow(ResourceKey.create(Registries.BIOME, BiomeMaterials.id("alien_forest")));
        var source = PlanetBiomeSource.forPlanet(List.of(forest), List.of(), 78123, p, registry);
        var ops = h.getLevel().registryAccess().createSerializationContext(NbtOps.INSTANCE);
        var restored = PlanetBiomeSource.CODEC
                .codec()
                .parse(
                        ops,
                        PlanetBiomeSource.CODEC.codec().encodeStart(ops, source).getOrThrow())
                .getOrThrow();
        var density = new PlanetDensity(78123, "temperate", 63, true, true, "density", true, 2.25);
        var copy = PlanetDensity.CODEC
                .codec()
                .parse(
                        ops,
                        PlanetDensity.CODEC.codec().encodeStart(ops, density).getOrThrow())
                .getOrThrow();
        var found = new HashSet<String>();
        for (int x = -2048; x < 2048; x += 32)
            for (int z = -2048; z < 2048; z += 32) {
                int top = (int) PlanetWatershed.height(78123, 63, 2.25, x, z);
                for (int y : new int[] {top, top - 35, 40, -40}) {
                    var biome = source.getNoiseBiome(x >> 2, y >> 2, z >> 2, null);
                    found.add(biome.unwrapKey().orElseThrow().identifier().toString());
                    h.assertTrue(
                            biome.equals(restored.getNoiseBiome(x >> 2, y >> 2, z >> 2, null)),
                            "Saved biome source changed");
                }
                var at = new DensityFunction.SinglePointContext(x, 40, z);
                h.assertTrue(density.compute(at) == copy.compute(at), "Saved density changed");
            }
        h.assertTrue(
                found.containsAll(List.of(
                        "adv_rocketry:marsh",
                        "adv_rocketry:deepswamp",
                        "adv_rocketry:alien_river",
                        "adv_rocketry:alien_forest",
                        "minecraft:lush_caves",
                        "minecraft:dripstone_caves",
                        "adv_rocketry:root_caverns")),
                "Missing connected habitats: " + found);
        p.generationVersion = 2;
        h.assertTrue(!PlanetWatershed.enabled(p), "Existing terrain silently changed");
        p.generationVersion = 3;
        p.atmosphere = 0;
        h.assertTrue(!PlanetWatershed.enabled(p), "Watershed on airless planet");
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 2400)
    public static void undergroundRiverHasWaterAndAirAboveIt(GameTestHelper h) {
        Planet p = new Planet(9831, "Underground river");
        p.gravity = 1.5f;
        p.biomes.add(BiomeMaterials.id("alien_forest"));
        p.structures = false;
        var level = PlanetRuntime.create(h.getLevel().getServer(), p);
        long seed = ((PlanetTerrain) level.getChunkSource().getGenerator()).terrainSeed();
        BlockPos chosen = null;
        outer:
        for (int x = -512; x < 512; x += 8)
            for (int z = -512; z < 512; z += 8) {
                var sample = PlanetWatershed.sample(seed, p.gravity, x, z);
                double top = PlanetWatershed.height(seed, 63, p.gravity, x, z);
                if (sample.underground() < .015 && top > 72 && PlanetLandforms.continents(seed, x, z) > -.3) {
                    chosen = new BlockPos(x, PlanetWatershed.waterLevel(63), z);
                    break outer;
                }
            }
        h.assertTrue(chosen != null, "No underground river found");
        level.getChunkAt(chosen);
        h.assertTrue(level.getFluidState(chosen).is(FluidTags.WATER), "Underground channel is dry at " + chosen);
        h.assertTrue(
                level.getFluidState(chosen.above(4)).isEmpty()
                        && !level.getBlockState(chosen.above(4)).isSolid(),
                "Underground channel blocked at " + chosen + ": " + level.getBlockState(chosen.above(4)));
        h.assertTrue(level.getBlockState(chosen.below(4)).isSolid(), "River has no bed");
        System.out.println("AR_WATERSHED_RIVER " + chosen + " seed=" + seed);
        BlockPos river = chosen;
        level.setChunkForced(river.getX() >> 4, river.getZ() >> 4, true);
        h.runAfterDelay(80, () -> {
            boolean dry = level.getFluidState(river.above(4)).isEmpty()
                    && !level.getBlockState(river.above(4)).isSolid();
            level.setChunkForced(river.getX() >> 4, river.getZ() >> 4, false);
            h.assertTrue(dry, "Underground river blocked after fluid ticks: " + level.getBlockState(river.above(4)));
            h.succeed();
        });
    }
}
