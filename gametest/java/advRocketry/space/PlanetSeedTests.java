package advRocketry.space;

import advRocketry.testing.GameTest;
import advRocketry.testing.GameTestHolder;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;

@GameTestHolder("adv_rocketry")
public final class PlanetSeedTests {
    @GameTest(template = "empty")
    public static void planetSeedReachesNativeNoiseAndClimate(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        var galaxy = GalaxyData.get(server);
        var planet = new Planet(2978, "Independent terrain seed");
        // This test covers native RandomState seeding; v2 fields persist their own seed.
        planet.generationVersion = 1;
        planet.biomes.add(Identifier.parse("minecraft:plains"));
        galaxy.planets.put(planet.id, planet);
        galaxy.setDirty();
        var level = PlanetRuntime.create(server, planet);
        long base = server.getWorldGenSettings().options().seed();
        long seed = base + planet.id * 341873128712L;
        helper.assertTrue(level.getSeed() == seed, "Planet returned the shared Overworld terrain seed");
        var generator = (PlanetTerrain) level.getChunkSource().getGenerator();
        var noises = level.registryAccess().lookupOrThrow(Registries.NOISE);
        var expected =
                RandomState.create(noises, seed, generator.generatorSettings().value());
        var shared =
                RandomState.create(noises, base, generator.generatorSettings().value());
        var actual = level.getChunkSource().randomState();
        boolean distinct = false;
        for (int x = -64; x <= 64; x += 32) {
            var sample =
                    actual.createClimateSampler(SamplerContext.EMPTY_UNCACHED).sample(x, 16, 41);
            helper.assertTrue(
                    sample.equals(expected.createClimateSampler(SamplerContext.EMPTY_UNCACHED)
                            .sample(x, 16, 41)),
                    "Native chunk noise initialized before the planet seed became available");
            distinct |= !sample.equals(
                    shared.createClimateSampler(SamplerContext.EMPTY_UNCACHED).sample(x, 16, 41));
        }
        helper.assertTrue(distinct, "Planet climate/noise still duplicates the Overworld");
        helper.succeed();
    }
}
