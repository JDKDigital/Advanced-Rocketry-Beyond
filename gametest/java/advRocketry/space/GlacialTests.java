package advRocketry.space;

import advRocketry.testing.GameTest;
import advRocketry.testing.GameTestHolder;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.DensityFunction;

@GameTestHolder("frontier_review")
public final class GlacialTests {
    @GameTest(template = "empty", timeoutTicks = 400)
    public static void glaciersRespectGravityAndSavedProfiles(GameTestHelper h) {
        Planet p = new Planet(9960, "Glacial profile");
        p.temperature = 230;
        p.biomes.add(BiomeMaterials.id("crystalchasms"));
        h.assertTrue(PlanetLandforms.profile(p).equals("glacial"), "No automatic glacial profile");
        p.generationVersion = 7;
        h.assertTrue(PlanetLandforms.profile(p).equals("temperate"), "Old profile changed");
        p.generationVersion = 8;
        p.biomes.add(BiomeMaterials.id("alien_forest"));
        h.assertTrue(PlanetLandforms.profile(p).equals("temperate"), "Mixed palette forced glacial");
        long seed = 892142;
        int cuts = 0, shelves = 0, passages = 0;
        var density = new PlanetDensity(seed, "glacial", 63, false, true, "density", false, 1, true);
        var copy = PlanetDensity.CODEC
                .codec()
                .parse(
                        JsonOps.INSTANCE,
                        PlanetDensity.CODEC
                                .codec()
                                .encodeStart(JsonOps.INSTANCE, density)
                                .getOrThrow())
                .getOrThrow();
        for (int x = -1536; x <= 1536; x += 24)
            for (int z = -1536; z <= 1536; z += 24) {
                double top = PlanetGlaciers.height(seed, 63, 1, x, z);
                h.assertTrue(PlanetGlaciers.height(seed, 63, 3, x, z) <= top, "Gravity raised a crevasse");
                if (PlanetGlaciers.uncutHeight(seed, 63, x, z) - top > 18) cuts++;
                if (PlanetGlaciers.fracture(seed, x, z) < .015 && top > 0)
                    h.assertTrue(
                            PlanetGlaciers.density(seed, 63, 1, true, x, top - 3, z) < 0,
                            "Crevasse sealed above passage");
                if (PlanetGlaciers.coast(seed, x, z) > .95 && PlanetGlaciers.fracture(seed, x, z) > .15) {
                    shelves++;
                    h.assertTrue(PlanetGlaciers.density(seed, 63, 1, false, x, 57, z) < 0, "Shelf not undercut");
                    h.assertTrue(PlanetGlaciers.density(seed, 63, 1, false, x, 66, z) > 0, "Shelf roof missing");
                }
                int y = (int) PlanetGlaciers.uncutHeight(seed, 63, x, z) - 24;
                double solid = PlanetGlaciers.density(seed, 63, 1, false, x, y, z);
                double cave = PlanetGlaciers.density(seed, 63, 1, true, x, y, z);
                if (solid > 0 && cave < 0) passages++;
                h.assertTrue(cave <= solid, "Caves added terrain");
                var c = new DensityFunction.SinglePointContext(x, y, z);
                h.assertTrue(copy.compute(c) == density.compute(c), "Glacial codec changed");
            }
        h.assertTrue(
                cuts > 100 && shelves > 100 && passages > 50,
                "Missing glacial features: " + cuts + " " + shelves + " " + passages);
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 2400)
    public static void generatedShelfAndSubglacialPassage(GameTestHelper h) {
        Planet p = new Planet(9961, "Ice shelves");
        p.temperature = 230;
        p.structures = false;
        p.volcanoes = false;
        p.geodes = false;
        p.biomes.add(BiomeMaterials.id("crystalchasms"));
        var level = PlanetRuntime.create(h.getLevel().getServer(), p);
        var gen = (PlanetTerrain) level.getChunkSource().getGenerator();
        long seed = gen.terrainSeed();
        BlockPos shelf = null, tunnel = null;
        for (int x = -2048; x <= 2048 && (shelf == null || tunnel == null); x += 16)
            for (int z = -2048; z <= 2048; z += 16) {
                if (shelf == null && PlanetGlaciers.coast(seed, x, z) > .99 && PlanetGlaciers.fracture(seed, x, z) > .2)
                    shelf = new BlockPos(x, 66, z);
                double f = PlanetGlaciers.fracture(seed, x, z);
                int cy = (int) PlanetGlaciers.uncutHeight(seed, 63, x, z) - 24;
                if (tunnel == null && f > .07 && f < .09 && cy > 75 && PlanetGlaciers.coast(seed, x, z) < .1)
                    tunnel = new BlockPos(x, cy, z);
            }
        h.assertTrue(shelf != null && tunnel != null, "Missing test sites");
        level.getChunkAt(shelf);
        level.getChunkAt(tunnel);
        h.assertTrue(
                level.getBlockState(shelf).is(Blocks.PACKED_ICE),
                "Shelf is not packed ice: " + level.getBlockState(shelf));
        h.assertTrue(!level.getBlockState(shelf.atY(57)).isSolid(), "Shelf underside filled with solid terrain");
        h.assertTrue(level.isEmptyBlock(tunnel), "Subglacial passage blocked: " + level.getBlockState(tunnel));
        String biome =
                level.getBiome(tunnel).unwrapKey().orElseThrow().identifier().toString();
        h.assertTrue(biome.equals("adv_rocketry:subglacial_caves"), "Wrong subglacial habitat: " + biome);
        System.out.println("GLACIAL_SITES shelf=" + shelf + " tunnel=" + tunnel);
        h.succeed();
    }
}
