package advRocketry.space;

import advRocketry.testing.GameTest;
import advRocketry.testing.GameTestHolder;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.densityfunction.DensityBuffer;
import net.minecraft.world.level.levelgen.densityfunction.DensitySampler;
import net.minecraft.world.level.levelgen.densityfunction.DensityVolume;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;

@GameTestHolder("adv_rocketry")
public final class RiverTests {
    @GameTest(template = "empty")
    public static void terrainKeepsPrivatePlanetSnapshot(GameTestHelper helper) {
        var registries = helper.getLevel().registryAccess();
        var biomes = registries.lookupOrThrow(Registries.BIOME);
        var plains = biomes.getOrThrow(ResourceKey.create(Registries.BIOME, Identifier.withDefaultNamespace("plains")));
        Planet planet = new Planet(9088, "Snapshot");
        planet.biomes.add(Identifier.withDefaultNamespace("plains"));
        var generator = new PlanetTerrain(
                new PlanetBiomeSource(List.of(plains), 1),
                registries.lookupOrThrow(Registries.NOISE_SETTINGS).getOrThrow(NoiseGeneratorSettings.OVERWORLD),
                planet,
                1);
        planet.atmosphere = 0;
        planet.biomes.clear();
        var ops = registries.createSerializationContext(NbtOps.INSTANCE);
        var saved = (CompoundTag)
                PlanetTerrain.CODEC.codec().encodeStart(ops, generator).getOrThrow();
        var snapshot = Planet.load(saved.getCompoundOrEmpty("planet"));
        helper.assertTrue(
                snapshot.atmosphere == 100 && snapshot.biomes.size() == 1,
                "Worldgen retained mutable gameplay planet state");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void originalRiverClimateRulesAndNativeValleys(GameTestHelper helper) {
        Planet planet = new Planet(1004, "River rules");
        helper.assertTrue(planet.hasRivers(), "Temperate planets lost their original default rivers");
        planet.atmosphere = 25;
        helper.assertTrue(!planet.hasRivers(), "Vacuum boundary enabled natural rivers");
        planet.atmosphere = 26;
        planet.temperature = 250;
        helper.assertTrue(!planet.hasRivers(), "Frigid boundary enabled natural rivers");
        planet.temperature = 251;
        helper.assertTrue(planet.hasRivers(), "Cold planets with enough pressure lost rivers");
        planet.temperature = 451;
        helper.assertTrue(!planet.hasRivers(), "Very hot planets enabled natural rivers");
        planet.forceRivers = true;
        helper.assertTrue(Planet.load(planet.save()).hasRivers(), "Forced rivers did not survive saving");
        var registry = helper.getLevel().registryAccess().lookupOrThrow(Registries.BIOME);
        var plains =
                registry.getOrThrow(ResourceKey.create(Registries.BIOME, Identifier.withDefaultNamespace("plains")));
        var snowy = registry.getOrThrow(
                ResourceKey.create(Registries.BIOME, Identifier.withDefaultNamespace("snowy_plains")));
        var ocean = registry.getOrThrow(ResourceKey.create(Registries.BIOME, Identifier.withDefaultNamespace("ocean")));
        var river = registry.getOrThrow(ResourceKey.create(Registries.BIOME, Identifier.withDefaultNamespace("river")));
        var frozen = registry.getOrThrow(
                ResourceKey.create(Registries.BIOME, Identifier.withDefaultNamespace("frozen_river")));
        var source = new PlanetBiomeSource(List.of(plains), List.of(), 7L, Optional.of(river), Optional.of(frozen));
        helper.assertTrue(
                source.getNoiseBiome(0, 0, 0, climate(.5, 0)).is(river), "Native valley did not select a river biome");
        helper.assertTrue(source.getNoiseBiome(0, 0, 0, climate(.5, .4)).is(plains), "River replaced non-valley land");
        helper.assertTrue(source.getNoiseBiome(0, 0, 0, climate(-.5, 0)).is(plains), "River replaced offshore terrain");
        var cold = new PlanetBiomeSource(List.of(snowy), List.of(), 7L, Optional.of(river), Optional.of(frozen));
        helper.assertTrue(
                cold.getNoiseBiome(0, 0, 0, climate(.5, 0)).is(frozen), "Cold valley did not select a frozen river");
        var sea = new PlanetBiomeSource(List.of(ocean), List.of(), 7L, Optional.of(river), Optional.of(frozen));
        helper.assertTrue(
                sea.getNoiseBiome(0, 0, 0, climate(.5, 0)).is(ocean), "River overlay replaced an ocean biome");
        var ops = RegistryOps.create(NbtOps.INSTANCE, helper.getLevel().registryAccess());
        var encoded = PlanetBiomeSource.CODEC.codec().encodeStart(ops, source).getOrThrow();
        var decoded = PlanetBiomeSource.CODEC.codec().parse(ops, encoded).getOrThrow();
        helper.assertTrue(
                decoded.getNoiseBiome(0, 0, 0, climate(.5, 0)).is(river),
                "River source did not survive generator reload");
        helper.succeed();
    }

    private static Climate.Sampler climate(double continent, double weirdness) {
        var zero = fixed(0);
        return new Climate.Sampler(zero, zero, fixed((float) continent), zero, zero, fixed((float) weirdness));
    }

    private static DensitySampler.Bound fixed(float value) {
        DensitySampler sampler = new DensitySampler() {
            @Override
            public void sampleVolume(SamplerContext context, DensityBuffer output, DensityVolume volume) {
                DensitySampler.sampleVolumeNaive(context, output, volume, this);
            }

            @Override
            public float sampleValue(SamplerContext context, int x, int y, int z) {
                return value;
            }
        };
        return sampler.bind(SamplerContext.EMPTY_UNCACHED);
    }
}
