package advRocketry.space;

import advRocketry.testing.GameTest;
import advRocketry.testing.GameTestHolder;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;

@GameTestHolder("frontier_review")
public final class FractureTests {
    @GameTest(template = "empty", timeoutTicks = 400)
    public static void layersGravityAndSavedFields(GameTestHelper h) {
        long seed = 718341;
        int multiple = 0, empty = 0, carved = 0;
        var old = new PlanetDensity(seed, "fractured", 63, false, true, "density");
        var fresh = new PlanetDensity(seed, "fractured", 63, false, true, "density", false, 1, true);
        var restored = PlanetDensity.CODEC
                .codec()
                .parse(
                        JsonOps.INSTANCE,
                        PlanetDensity.CODEC
                                .codec()
                                .encodeStart(JsonOps.INSTANCE, fresh)
                                .getOrThrow())
                .getOrThrow();
        h.assertTrue(
                !PlanetGeology.enabled(5, "fractured") && PlanetGeology.enabled(6, "fractured"), "Version gate failed");
        for (int x = -512; x <= 512; x += 32)
            for (int z = -512; z <= 512; z += 32) {
                int spans = 0;
                boolean previous = false;
                for (int y = -64; y < 320; y += 4) {
                    double solid = PlanetFractures.density(seed, 63, 1, false, x, y, z);
                    double cave = PlanetFractures.density(seed, 63, 1, true, x, y, z);
                    boolean present = solid > 0;
                    if (present && !previous) spans++;
                    if (!present && previous)
                        h.assertTrue(
                                PlanetFractures.depth(seed, 63, x, y, z) < 5, "Exposed lower shelf treated as a cave");
                    previous = present;
                    if (solid > 0 && cave < 0) carved++;
                    h.assertTrue(cave <= solid, "Caves added solid terrain");
                    h.assertTrue(
                            PlanetFractures.density(seed, 63, 3, false, x, y, z) >= solid, "Gravity thinned an island");
                    var c = new int[] {x, y, z};
                    h.assertTrue(
                            old.compute(c[0], c[1], c[2])
                                    == PlanetLandforms.density(seed, "fractured", 63, false, true, x, y, z),
                            "Old terrain changed");
                    h.assertTrue(
                            fresh.compute(c[0], c[1], c[2]) == restored.compute(c[0], c[1], c[2]),
                            "Density codec changed terrain");
                }
                if (spans > 1) multiple++;
                if (spans == 0) empty++;
                h.assertTrue(PlanetFractures.density(seed, 63, 1, false, x, -64, z) < 0, "Solid void floor");
            }
        h.assertTrue(
                multiple > 30 && empty > 10 && carved > 10,
                "Missing layered islands, voids or caves: " + multiple + " " + empty + " " + carved);
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 2400)
    public static void realChunksHaveSeparatedDryIslands(GameTestHelper h) {
        Planet p = new Planet(9940, "Fracture review");
        p.terrain = TerrainType.ASTEROID;
        p.atmosphere = 0;
        p.caves = false;
        p.structures = false;
        p.volcanoes = false;
        p.geodes = false;
        p.biomes.add(BiomeMaterials.id("moon"));
        var level = PlanetRuntime.create(h.getLevel().getServer(), p);
        long seed = ((PlanetTerrain) level.getChunkSource().getGenerator()).terrainSeed();
        BlockPos target = null;
        for (int x = -512; x <= 512 && target == null; x += 16)
            for (int z = -512; z <= 512; z += 16) {
                int spans = 0;
                boolean previous = false;
                for (int y = -40; y < 280; y += 4) {
                    boolean solid = PlanetFractures.density(seed, 63, 1, false, x, y, z) > .1;
                    if (solid && !previous) spans++;
                    previous = solid;
                }
                if (spans >= 3) {
                    target = new BlockPos(x, 0, z);
                    break;
                }
            }
        h.assertTrue(target != null, "No three-layer sample");
        level.getChunkAt(target);
        int spans = 0;
        boolean previous = false;
        for (int y = -64; y < 320; y++) {
            var state = level.getBlockState(target.atY(y));
            boolean solid = !state.isAir();
            h.assertTrue(
                    state.getFluidState().isEmpty(), "Fluid in fractured terrain at " + target.atY(y) + ": " + state);
            if (solid && !previous) spans++;
            previous = solid;
        }
        h.assertTrue(spans >= 3, "Generated chunk lost island layers: " + spans);
        h.assertTrue(level.isEmptyBlock(target.atY(-64)), "Generated void floor is solid");
        System.out.println("FRACTURE_CHUNK " + target + " spans=" + spans);
        h.succeed();
    }
}
