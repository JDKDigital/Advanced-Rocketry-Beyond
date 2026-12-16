package advRocketry.space;

import advRocketry.testing.GameTest;
import advRocketry.testing.GameTestHolder;
import com.mojang.serialization.JsonOps;
import java.util.List;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;

@GameTestHolder("marine_review")
public final class MarineTests {
    @GameTest(template = "empty", timeoutTicks = 400)
    public static void oceanOnlyPaletteKeepsDryLandAndDepthBoundaries(GameTestHelper h) {
        var access = h.getLevel().registryAccess();
        var registry = access.lookupOrThrow(Registries.BIOME);
        var deep = registry.getOrThrow(ResourceKey.create(Registries.BIOME, Identifier.parse("marine_review:trench")));
        var shallow = registry.getOrThrow(ResourceKey.create(Registries.BIOME, Identifier.parse("marine_review:reef")));
        Planet p = new Planet(9860, "Marine test");
        p.caves = false;
        long seed = 78123;
        var source = PlanetBiomeSource.forPlanet(List.of(deep, shallow), List.of(), seed, p, registry);
        var ops = access.createSerializationContext(JsonOps.INSTANCE);
        var encoded = PlanetBiomeSource.CODEC.codec().encodeStart(ops, source).getOrThrow();
        var restored = PlanetBiomeSource.CODEC.codec().parse(ops, encoded).getOrThrow();
        int deepCount = 0, shallowCount = 0, landCount = 0;
        for (int x = -4096; x <= 4096; x += 32)
            for (int z = -4096; z <= 4096; z += 32) {
                var biome = source.getNoiseBiome(x / 4, 32, z / 4, null);
                h.assertTrue(biome.equals(restored.getNoiseBiome(x / 4, 32, z / 4, null)), "Codec changed habitat");
                double depth = 63 - PlanetWatershed.height(seed, 63, p.gravity, x, z);
                if (PlanetMarineHabitat.ocean(biome)) {
                    h.assertTrue(depth >= 3 && PlanetLandforms.continents(seed, x, z) < -.25, "Ocean on dry land");
                    if (biome.equals(deep)) {
                        deepCount++;
                        h.assertTrue(depth >= 24, "Deep ocean in shallows");
                    }
                    if (biome.equals(shallow)) {
                        shallowCount++;
                        h.assertTrue(depth < 24, "Shallows in deep ocean");
                    }
                } else {
                    landCount++;
                    h.assertTrue(source.possibleBiomes().contains(biome), "Undeclared fallback");
                }
            }
        h.assertTrue(deepCount > 0 && shallowCount > 0 && landCount > 0, "Missing marine or land habitat");
        encoded.getAsJsonObject().remove("ocean_habitats");
        PlanetBiomeSource.CODEC.codec().parse(ops, encoded).getOrThrow();
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void waterHabitatsRejectLavaVacuumAndSpace(GameTestHelper h) {
        Planet p = new Planet(9861, "Water eligibility");
        h.assertTrue(PlanetMarineHabitat.supportsWater(p), "Temperate water rejected");
        p.ocean = Identifier.withDefaultNamespace("lava");
        h.assertTrue(!PlanetMarineHabitat.supportsWater(p), "Lava accepted");
        p.ocean = Identifier.withDefaultNamespace("water");
        p.atmosphere = 0;
        h.assertTrue(!PlanetMarineHabitat.supportsWater(p), "Vacuum accepted");
        p.atmosphere = 100;
        p.terrain = TerrainType.SPACE;
        h.assertTrue(!PlanetMarineHabitat.supportsWater(p), "Space accepted");
        h.succeed();
    }
}
