package advRocketry.space;

import advRocketry.testing.GameTest;
import advRocketry.testing.GameTestHolder;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;

@GameTestHolder("geology_review")
public final class GeologyTests {
    @GameTest(template = "empty", timeoutTicks = 2400)
    public static void aridChunksRetainCustomOresAndDrySurface(GameTestHelper h) {
        Planet p = new Planet(9902, "Arid ores");
        p.temperature = 390;
        p.caves = false;
        p.structures = false;
        p.volcanoes = false;
        p.geodes = false;
        p.biomes.add(BiomeMaterials.id("hotdryrock"));
        p.ores.add(new PlanetOres.Entry(Identifier.withDefaultNamespace("diamond_ore"), 20, 50, 12, 16));
        var level = PlanetRuntime.create(h.getLevel().getServer(), p);
        var generator = (PlanetTerrain) level.getChunkSource().getGenerator();
        int ore = 0;
        for (int cx = 0; cx < 2; cx++)
            for (int cz = 0; cz < 2; cz++) {
                var chunk = level.getChunk(cx, cz);
                for (int x = cx * 16; x < cx * 16 + 16; x++)
                    for (int z = cz * 16; z < cz * 16 + 16; z++) {
                        int top = level.getHeight(Heightmap.Types.OCEAN_FLOOR, x, z);
                        h.assertTrue(
                                top > 63,
                                "Arid surface flooded at " + x + "," + z + " top=" + top + " expected="
                                        + generator.surfaceHeight(x, z) + " profile=" + p.noiseProfile + " block="
                                        + level.getBlockState(new BlockPos(x, 80, z)));
                        h.assertTrue(Math.abs(top - generator.surfaceHeight(x, z)) < 15, "Arid height sampler drifted");
                        for (int y = 20; y <= 50; y++)
                            if (chunk.getBlockState(new BlockPos(x, y, z)).is(Blocks.DIAMOND_ORE)) ore++;
                    }
            }
        h.assertTrue(ore > 0, "Custom ore override lost in eroded terrain");
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 400)
    public static void hostileFieldsPreserveLegacyAndCaveToggle(GameTestHelper h) {
        long seed = 78123;
        int tubes = 0, cuts = 0;
        h.assertTrue(Double.isFinite(PlanetGeology.height(seed, "arid", 319, 1, 0, 0)), "High sea level failed");
        var legacy = new PlanetDensity(seed, "volcanic", 63, true, true, "density");
        var current = new PlanetDensity(seed, "volcanic", 63, true, true, "density", false, 1, true);
        var encoded = PlanetDensity.CODEC
                .codec()
                .encodeStart(JsonOps.INSTANCE, current)
                .getOrThrow();
        var restored =
                PlanetDensity.CODEC.codec().parse(JsonOps.INSTANCE, encoded).getOrThrow();
        encoded.getAsJsonObject().remove("hostile_geology");
        var old = PlanetDensity.CODEC.codec().parse(JsonOps.INSTANCE, encoded).getOrThrow();
        for (int x = -1024; x <= 1024; x += 16)
            for (int z = -1024; z <= 1024; z += 16) {
                double top = PlanetGeology.height(seed, "volcanic", 63, 1, x, z);
                double high = PlanetGeology.height(seed, "volcanic", 63, 3, x, z);
                h.assertTrue(high <= top + .00001, "Gravity raised volcanic channel");
                if (high < top - 1) cuts++;
                int y = (int) Math.round(PlanetGeology.tubeCenter(seed, 63, 1, x, z));
                var at = new int[] {x, y, z};
                h.assertTrue(
                        current.compute(at[0], at[1], at[2]) == restored.compute(at[0], at[1], at[2]),
                        "Density codec changed geometry");
                h.assertTrue(
                        old.compute(at[0], at[1], at[2]) == legacy.compute(at[0], at[1], at[2]),
                        "Old density acquired new geology");
                double solid = PlanetGeology.density(seed, "volcanic", 63, 1, false, x, y, z);
                if (PlanetGeology.tubeDensity(seed, 63, 1, x, y, z) < -.4 && y > 0) {
                    tubes++;
                    h.assertTrue(solid > 0 && current.compute(at[0], at[1], at[2]) < 0, "Tube or cave toggle failed");
                    h.assertTrue(top - y > 14, "Tube roof too thin");
                }
                double dry = PlanetGeology.height(seed, "arid", 63, 1, x, z);
                h.assertTrue(dry >= 66 && Double.isFinite(dry), "Dry gully below sea level");
                h.assertTrue(
                        PlanetGeology.height(seed, "arid", 63, 3, x, z) <= dry + .00001, "Gravity raised dry gully");
            }
        h.assertTrue(tubes > 20 && cuts > 50, "Missing tubes or channels");
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 2400)
    public static void volcanicChannelsAndRoofedTubesGenerate(GameTestHelper h) {
        Planet p = new Planet(9900, "Volcanic geology");
        p.terrain = TerrainType.VOLCANIC;
        p.temperature = 600;
        p.ocean = Identifier.withDefaultNamespace("lava");
        p.structures = false;
        p.volcanoes = false;
        p.geodes = false;
        p.biomes.add(BiomeMaterials.id("volcanic"));
        var level = PlanetRuntime.create(h.getLevel().getServer(), p);
        long seed = ((PlanetTerrain) level.getChunkSource().getGenerator()).terrainSeed();
        BlockPos channel = null, tube = null;
        for (int x = -1024; x <= 1024 && (channel == null || tube == null); x += 4)
            for (int z = -1024; z <= 1024; z += 4) {
                double top = PlanetGeology.height(seed, "volcanic", 63, 1, x, z);
                if (channel == null && top < 56) channel = new BlockPos(x, 62, z);
                int y = (int) Math.round(PlanetGeology.tubeCenter(seed, 63, 1, x, z));
                if (tube == null
                        && y > 72
                        && PlanetGeology.tubeDensity(seed, 63, 1, x, y, z) < -.65
                        && PlanetGeology.density(seed, "volcanic", 63, 1, true, x, y + 10, z) > .2)
                    tube = new BlockPos(x, y, z);
            }
        h.assertTrue(channel != null && tube != null, "Missing volcanic test sites");
        level.getChunkAt(channel);
        level.getChunkAt(tube);
        h.assertTrue(level.getFluidState(channel).is(FluidTags.LAVA), "Volcanic channel not lava-filled: " + channel);
        h.assertTrue(level.isEmptyBlock(tube), "Lava tube is obstructed: " + tube + " " + level.getBlockState(tube));
        h.assertTrue(level.getBlockState(tube.above(10)).isSolid(), "Tube has no roof");
        System.out.println("GEOLOGY_SITES channel=" + channel + " tube=" + tube);
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 400)
    public static void aridProfileAndVersionPersist(GameTestHelper h) {
        Planet p = new Planet(9901, "Arid geology");
        p.temperature = 390;
        p.biomes.add(BiomeMaterials.id("hotdryrock"));
        h.assertTrue(PlanetLandforms.profile(p).equals("arid"), "Dry palette did not select arid terrain");
        p.generationVersion = 3;
        h.assertTrue(PlanetLandforms.profile(p).equals("temperate"), "Saved old planet changed profile");
        p.generationVersion = 4;
        var registry = h.getLevel().registryAccess().lookupOrThrow(Registries.BIOME);
        var biome = registry.getOrThrow(ResourceKey.create(Registries.BIOME, BiomeMaterials.id("hotdryrock")));
        var source = PlanetBiomeSource.forPlanet(List.of(biome), List.of(), 78123, p, registry);
        var ops = h.getLevel().registryAccess().createSerializationContext(JsonOps.INSTANCE);
        var restored = PlanetBiomeSource.CODEC
                .codec()
                .parse(
                        ops,
                        PlanetBiomeSource.CODEC.codec().encodeStart(ops, source).getOrThrow())
                .getOrThrow();
        h.assertTrue(
                source.possibleBiomes().stream()
                        .noneMatch(b -> b.unwrapKey()
                                .orElseThrow()
                                .identifier()
                                .getPath()
                                .equals("lush_caves")),
                "Lush cave in arid palette");
        for (int x = -512; x <= 512; x += 16) {
            int top = (int) PlanetGeology.height(78123, "arid", 63, 1, x, 0);
            h.assertTrue(
                    source.getNoiseBiome(x / 4, (top - 32) / 4, 0, null)
                            .equals(restored.getNoiseBiome(x / 4, (top - 32) / 4, 0, null)),
                    "Arid source codec changed");
        }
        var encoded = PlanetDefinition.Terrain.CODEC
                .codec()
                .parse(
                        JsonOps.INSTANCE,
                        JsonParser.parseString("{\"noise_profile\":\"arid\",\"generation_version\":4}"))
                .getOrThrow();
        h.assertTrue(encoded.generationVersion() == 4, "Definition version failed");
        h.succeed();
    }
}
