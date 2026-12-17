package advRocketry.space;

import advRocketry.ModTags;
import advRocketry.testing.GameTest;
import advRocketry.testing.GameTestHolder;
import com.mojang.serialization.JsonOps;
import java.util.List;
import java.util.Random;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.material.rule.MaterialRule;

@GameTestHolder("compat_review")
public final class BiomeCompatTests {
    @GameTest(template = "empty")
    public static void nautecClimateTagsGuideAutomaticSelection(GameTestHelper h) {
        Planet hot = new Planet(9880, "Hot ocean");
        hot.temperature = 350;
        Planet cold = new Planet(9881, "Cold ocean");
        cold.temperature = 260;
        boolean reef = false, trench = false;
        for (int seed = 0; seed < 400; seed++) {
            var warm = PlanetBiomeCatalog.select(hot, new Random(seed));
            var cool = PlanetBiomeCatalog.select(cold, new Random(seed));
            h.assertTrue(!warm.contains(Identifier.parse("nautec:abyssal_trench")), "Cold trench entered hot palette");
            h.assertTrue(
                    !cool.contains(Identifier.parse("nautec:prismarine_reef"))
                            && !cool.contains(Identifier.parse("nautec:hydrothermal_vents")),
                    "Hot ocean entered cold palette");
            reef |= warm.contains(Identifier.parse("nautec:prismarine_reef"));
            trench |= cool.contains(Identifier.parse("nautec:abyssal_trench"));
        }
        h.assertTrue(reef && trench, "Nautec climates never selected");
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 2400)
    public static void nautecOceanBiomesGenerateOnPlanets(GameTestHelper h) {
        var registry = h.getLevel().registryAccess().lookupOrThrow(Registries.BIOME);
        int index = 0, totalNautecBlocks = 0;
        for (String name : List.of("abyssal_trench", "bioluminescent_grove", "hydrothermal_vents", "prismarine_reef")) {
            var id = Identifier.fromNamespaceAndPath("nautec", name);
            var holder = registry.getOrThrow(ResourceKey.create(Registries.BIOME, id));
            h.assertTrue(PlanetMarineHabitat.ocean(holder), "Nautec biome lacks ocean classification: " + name);
            Planet p = new Planet(9870 + index++, "Nautec " + name);
            p.biomes.add(id);
            p.structures = false;
            var level = PlanetRuntime.create(h.getLevel().getServer(), p);
            var generator = (PlanetTerrain) level.getChunkSource().getGenerator();
            var source = generator.getBiomeSource();
            long seed = generator.terrainSeed();
            BlockPos target = null;
            for (int x = -2048; x <= 2048 && target == null; x += 32)
                for (int z = -2048; z <= 2048; z += 32) {
                    boolean interior = true;
                    for (int dx = -2; dx <= 2; dx++)
                        for (int dz = -2; dz <= 2; dz++)
                            interior &= ((PlanetBiomeSource) source)
                                    .getNoiseBiome(x / 4 + dx, 15, z / 4 + dz, null)
                                    .equals(holder);
                    if (!interior) continue;
                    double depth = 63 - PlanetWatershed.height(seed, 63, p.gravity, x, z);
                    h.assertTrue(
                            depth >= 3 && (name.equals("prismarine_reef") ? depth < 24 : depth >= 24),
                            "Nautec depth mismatch: " + name);
                    target = new BlockPos(x, 60, z);
                    break;
                }
            h.assertTrue(target != null, "No suitable ocean found: " + name);
            int count = 0;
            for (int cx = (target.getX() >> 4) - 1; cx <= (target.getX() >> 4) + 1; cx++)
                for (int cz = (target.getZ() >> 4) - 1; cz <= (target.getZ() >> 4) + 1; cz++) {
                    var chunk = level.getChunk(cx, cz);
                    for (int x = 0; x < 16; x++)
                        for (int z = 0; z < 16; z++)
                            for (int y = -20; y < 64; y++) {
                                var block = chunk.getBlockState(new BlockPos(cx * 16 + x, y, cz * 16 + z))
                                        .getBlock();
                                if (BuiltInRegistries.BLOCK
                                        .getKey(block)
                                        .getNamespace()
                                        .equals("nautec")) count++;
                            }
                }
            h.assertTrue(level.getBiome(target).equals(holder), "Generated chunk lost Nautec biome: " + name);
            System.out.println("NAUTEC_PLANET " + name + " blocks=" + count + " at=" + target);
            totalNautecBlocks += count;
        }
        h.assertTrue(totalNautecBlocks > 0, "No Nautec feature blocks generated");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void installedFeatureModifiersReachPlanetBiomes(GameTestHelper h) {
        var registry = h.getLevel().registryAccess().lookupOrThrow(Registries.BIOME);
        var ocean = registry.getOrThrow(ResourceKey.create(Registries.BIOME, BiomeMaterials.id("oceanspires")));
        boolean nautec = ocean.value().getGenerationSettings().features().stream()
                .flatMap(set -> set.stream())
                .anyMatch(feature -> feature.unwrapKey()
                        .map(key -> key.identifier().getNamespace().equals("nautec"))
                        .orElse(false));
        h.assertTrue(nautec, "Nautec ocean modifier did not reach AR ocean biome");
        boolean geophilic = registry.listElements()
                .anyMatch(biome -> biome.value().getGenerationSettings().features().stream()
                        .flatMap(set -> set.stream())
                        .anyMatch(feature -> feature.unwrapKey()
                                .map(key -> key.identifier().getNamespace().equals("geophilic"))
                                .orElse(false)));
        h.assertTrue(geophilic, "No loaded biome retained Geophilic features");
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 2400)
    public static void installedBiomesStayInTheirPlanetHabitats(GameTestHelper h) {
        var registry = h.getLevel().registryAccess().lookupOrThrow(Registries.BIOME);
        for (String id : List.of(
                "incendium:volcanic_deltas",
                "nullscape:void_barrens",
                "biomesoplenty:glowing_grotto",
                "terralith:cave/fungal_caves"))
            h.assertTrue(
                    registry.getOrThrow(ResourceKey.create(Registries.BIOME, Identifier.parse(id)))
                            .is(ModTags.EXCLUDED_PLANET_BIOMES),
                    "Imported habitat entered ordinary surface pool: " + id);
        Planet normal = new Planet(9840, "Compat temperate");
        for (int seed = 0; seed < 20; seed++)
            for (var id : PlanetBiomeCatalog.select(normal, new Random(seed)))
                h.assertTrue(
                        !id.getNamespace().equals("incendium")
                                && !id.getNamespace().equals("nullscape")
                                && !id.getPath().startsWith("cave/"),
                        "Wrong surface climate: " + id);
        Planet hot = new Planet(9841, "Compat hot");
        hot.temperature = 600;
        hot.terrain = TerrainType.VOLCANIC;
        boolean incendium = false, bop = false;
        for (int seed = 0; seed < 100; seed++)
            for (var id : PlanetBiomeCatalog.select(hot, new Random(seed))) {
                incendium |= id.getNamespace().equals("incendium");
                bop |= id.toString().equals("biomesoplenty:erupting_inferno");
            }
        h.assertTrue(incendium && bop, "Missing installed hot biomes");
        normal.atmosphere = 0;
        h.assertTrue(
                PlanetBiomeCatalog.select(normal, new Random(1)).contains(Identifier.parse("nullscape:void_barrens")),
                "Missing Nullscape airless biomes");
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 2400)
    public static void importedSurfacesAndFeaturesGenerateWithoutBedrockRoofs(GameTestHelper h) {
        var registries = h.getLevel().registryAccess();
        var registry = registries.lookupOrThrow(Registries.BIOME);
        int n = 0;
        for (String id : List.of(
                "terralith:sakura_grove",
                "biomesoplenty:orchard",
                "incendium:volcanic_deltas",
                "nullscape:void_barrens")) {
            var holder = registry.getOrThrow(ResourceKey.create(Registries.BIOME, Identifier.parse(id)));
            var rules = PlanetBiomeSurfaces.rules(registries, List.of(holder));
            h.assertTrue(!rules.isEmpty(), "No imported surface rule: " + id);
            String encoded = MaterialRule.DIRECT_CODEC
                    .encodeStart(registries.createSerializationContext(JsonOps.INSTANCE), rules.getFirst())
                    .getOrThrow()
                    .toString();
            for (int at = encoded.indexOf("minecraft:bedrock");
                    at >= 0;
                    at = encoded.indexOf("minecraft:bedrock", at + 1))
                System.out.println("COMPAT_BEDROCK_REFERENCE " + id + " "
                        + encoded.substring(Math.max(0, at - 100), Math.min(encoded.length(), at + 100)));
            h.assertTrue(
                    !encoded.contains("\"Name\":\"minecraft:bedrock\"")
                            && !encoded.contains("\"result_state\":\"minecraft:bedrock\""),
                    "Imported bedrock roof: " + id);
            Planet p = new Planet(9843 + n++, "Compat " + id);
            p.biomes.add(Identifier.parse(id));
            p.structures = false;
            if (id.startsWith("incendium")) {
                p.temperature = 600;
                p.terrain = TerrainType.VOLCANIC;
                p.ocean = Identifier.withDefaultNamespace("lava");
            }
            if (id.startsWith("nullscape")) {
                p.atmosphere = 0;
                p.terrain = TerrainType.MOON;
            }
            var level = PlanetRuntime.create(h.getLevel().getServer(), p);
            for (int x = 0; x < 2; x++) for (int z = 0; z < 2; z++) level.getChunk(x, z);
            for (int y = 120; y < 140; y++)
                h.assertTrue(
                        !level.getBlockState(new BlockPos(8, y, 8)).is(Blocks.BEDROCK),
                        "Roof generated on planet " + id);
        }
        h.succeed();
    }
}
