package advRocketry.space;

import advRocketry.testing.GameTest;
import advRocketry.testing.GameTestHolder;
import com.mojang.serialization.JsonOps;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.Heightmap;

@GameTestHolder("frontier_review")
public final class FrontierTests {
    @GameTest(template = "empty", timeoutTicks = 400)
    public static void frontierFieldsAreContinuousAndVersioned(GameTestHelper h) {
        long seed = 89124;
        int basins = 0, rims = 0, rilles = 0, ridges = 0;
        for (int x = -1600; x <= 1600; x += 16)
            for (int z = -1600; z <= 1600; z += 16) {
                var basin = PlanetFrontiers.basin(seed, x, z);
                if (basin.interior() > .9) basins++;
                if (basin.rim() > .5) rims++;
                if (PlanetFrontiers.rille(seed, x, z) > .8) rilles++;
                double moon = PlanetFrontiers.lunarHeight(seed, 63, 1, x, z);
                double storm = PlanetFrontiers.stormHeight(seed, 63, 1, x, z);
                if (storm > 100) ridges++;
                h.assertTrue(Double.isFinite(moon) && moon >= -40 && moon <= 280, "Invalid lunar height");
                h.assertTrue(Double.isFinite(storm) && storm >= -40 && storm <= 280, "Invalid storm height");
                h.assertTrue(
                        PlanetFrontiers.lunarHeight(seed, 63, 3, x, z) <= moon + .000001, "Gravity raised a rille");
                if (x % 800 == 0)
                    h.assertTrue(
                            Math.abs(PlanetFrontiers.lunarHeight(seed, 63, 1, x - .001, z)
                                            - PlanetFrontiers.lunarHeight(seed, 63, 1, x + .001, z))
                                    < .05,
                            "Basin cell seam");
            }
        h.assertTrue(basins > 50 && rims > 50 && rilles > 50 && ridges > 50, "Missing frontier landforms");
        h.assertTrue(
                !PlanetGeology.enabled(4, "lunar") && PlanetGeology.enabled(5, "lunar"), "Lunar version gate failed");
        var old = new PlanetDensity(seed, "lunar", 63, true, true, "density");
        var copy = PlanetDensity.CODEC
                .codec()
                .parse(
                        JsonOps.INSTANCE,
                        PlanetDensity.CODEC
                                .codec()
                                .encodeStart(JsonOps.INSTANCE, old)
                                .getOrThrow())
                .getOrThrow();
        for (int x = -512; x < 512; x += 16)
            h.assertTrue(
                    copy.compute(new DensityFunction.SinglePointContext(x, 40, 0))
                            == PlanetLandforms.density(seed, "lunar", 63, true, true, x, 40, 0),
                    "Old lunar density changed");
        Planet p = new Planet(9920, "Storm profile");
        p.biomes.add(BiomeMaterials.id("stormland"));
        h.assertTrue(PlanetLandforms.profile(p).equals("storm"), "Storm auto profile failed");
        p.generationVersion = 4;
        h.assertTrue(PlanetLandforms.profile(p).equals("temperate"), "Old Stormland changed");
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 2400)
    public static void lunarBasinsAreDarkAndDryInThinAtmosphere(GameTestHelper h) {
        Planet p = new Planet(9921, "Lunar basins");
        p.terrain = TerrainType.MOON;
        p.atmosphere = 20;
        p.caves = false;
        p.structures = false;
        p.biomes.add(BiomeMaterials.id("moon"));
        p.biomes.add(BiomeMaterials.id("moondark"));
        var level = PlanetRuntime.create(h.getLevel().getServer(), p);
        var generator = (PlanetTerrain) level.getChunkSource().getGenerator();
        long seed = generator.terrainSeed();
        BlockPos target = null;
        for (int x = -800; x <= 800 && target == null; x += 8)
            for (int z = -800; z <= 800; z += 8)
                if (PlanetFrontiers.basin(seed, x, z).interior() > .98 && PlanetFrontiers.rille(seed, x, z) < .1) {
                    target = new BlockPos(x, 62, z);
                    break;
                }
        h.assertTrue(target != null, "No basin interior found");
        level.getChunkAt(target);
        int floor = level.getHeight(Heightmap.Types.OCEAN_FLOOR, target.getX(), target.getZ());
        h.assertTrue(floor < 60 && floor > 25, "Unexpected basin floor " + floor);
        h.assertTrue(level.isEmptyBlock(target), "Thin-atmosphere basin filled with fluid");
        h.assertTrue(
                level.getBlockState(new BlockPos(target.getX(), floor - 1, target.getZ()))
                        .is(BiomeMaterials.block("dark_regolith")),
                "Basin did not use dark regolith");
        System.out.println("FRONTIER_LUNAR " + target + " floor=" + floor);
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 2400)
    public static void stormRidgesGenerateAndCodecPersists(GameTestHelper h) {
        Planet p = new Planet(9922, "Storm ridges");
        p.caves = false;
        p.structures = false;
        p.biomes.add(BiomeMaterials.id("stormland"));
        var level = PlanetRuntime.create(h.getLevel().getServer(), p);
        var generator = (PlanetTerrain) level.getChunkSource().getGenerator();
        long seed = generator.terrainSeed();
        var registry = level.registryAccess().lookupOrThrow(Registries.BIOME);
        var source = PlanetBiomeSource.forPlanet(
                List.of(registry.getOrThrow(ResourceKey.create(Registries.BIOME, BiomeMaterials.id("stormland")))),
                List.of(),
                seed,
                p,
                registry);
        var ops = level.registryAccess().createSerializationContext(JsonOps.INSTANCE);
        var restored = PlanetBiomeSource.CODEC
                .codec()
                .parse(
                        ops,
                        PlanetBiomeSource.CODEC.codec().encodeStart(ops, source).getOrThrow())
                .getOrThrow();
        BlockPos target = null;
        for (int x = -800; x <= 800 && target == null; x += 16)
            for (int z = -800; z <= 800; z += 16)
                if (PlanetFrontiers.stormHeight(seed, 63, 1, x, z) > 105) {
                    target = new BlockPos(x, 120, z);
                    break;
                }
        h.assertTrue(target != null, "No storm ridge found");
        level.getChunkAt(target);
        int top = level.getHeight(Heightmap.Types.OCEAN_FLOOR, target.getX(), target.getZ());
        h.assertTrue(
                top > 95 && Math.abs(top - generator.surfaceHeight(target.getX(), target.getZ())) < 12,
                "Ridge height drifted");
        h.assertTrue(
                source.getNoiseBiome(target.getX() / 4, top / 4, target.getZ() / 4, null)
                        .equals(restored.getNoiseBiome(target.getX() / 4, top / 4, target.getZ() / 4, null)),
                "Storm source changed on reload");
        System.out.println("FRONTIER_STORM " + target + " top=" + top);
        h.succeed();
    }
}
