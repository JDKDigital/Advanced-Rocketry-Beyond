package advRocketry.space;

import advRocketry.testing.GameTest;
import advRocketry.testing.GameTestHolder;
import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.PalettedContainerFactory;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.chunk.status.ChunkStatus;

@GameTestHolder("plant_review")
public final class HabitatDepositTests {
    @GameTest(template = "empty")
    public static void depositTagsRequireBothBiomeAndHost(GameTestHelper h) {
        var registry = h.getLevel().registryAccess().lookupOrThrow(Registries.BIOME);
        for (int scenario = 0; scenario < 3; scenario++) {
            var biome = registry.getOrThrow(ResourceKey.create(
                    Registries.BIOME, Identifier.withDefaultNamespace(scenario == 1 ? "plains" : "desert")));
            var host = (scenario == 2 ? Blocks.DIRT : Blocks.GRAVEL).defaultBlockState();
            int deposits = 0;
            for (int seed = 0; seed < 16; seed++) {
                var chunk = new ProtoChunk(
                        new ChunkPos(0, 0),
                        UpgradeData.EMPTY,
                        h.getLevel(),
                        PalettedContainerFactory.create(h.getLevel().registryAccess()),
                        null);
                chunk.fillBiomesFromNoise((x, y, z, sampler) -> biome, null);
                chunk.setPersistedStatus(ChunkStatus.BIOMES);
                for (int x = 0; x < 16; x++)
                    for (int z = 0; z < 16; z++) chunk.setBlockState(new BlockPos(x, 60, z), host, 3);
                PlanetHabitatDeposits.generate(chunk, new Planet(9990, "Tagged deposits"), seed);
                for (int x = 0; x < 16; x++)
                    for (int z = 0; z < 16; z++)
                        if (chunk.getBlockState(new BlockPos(x, 60, z)).is(Blocks.CLAY)) deposits++;
            }
            h.assertTrue(
                    scenario == 0 ? deposits > 0 : deposits == 0, "Biome/host opt-in failed for scenario " + scenario);
        }
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void terrainDefinitionsAcceptCurrentAndPreserveExplicitLegacyVersion(GameTestHelper h) {
        var data = new JsonObject();
        var codec = PlanetDefinition.Terrain.CODEC.codec();
        var current = codec.parse(JsonOps.INSTANCE, data).getOrThrow();
        h.assertTrue(current.generationVersion() == Planet.CURRENT_GENERATION_VERSION, "Wrong new definition default");
        var encoded = codec.encodeStart(JsonOps.INSTANCE, current).getOrThrow();
        h.assertTrue(
                codec.parse(JsonOps.INSTANCE, encoded).getOrThrow().generationVersion() == 9,
                "Current roundtrip failed");
        data.addProperty("generation_version", 8);
        h.assertTrue(
                codec.parse(JsonOps.INSTANCE, data).getOrThrow().generationVersion() == 8,
                "Legacy definition upgraded");
        data.addProperty("generation_version", 10);
        h.assertTrue(codec.parse(JsonOps.INSTANCE, data).error().isPresent(), "Future version accepted");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void depositsRespectDepthSubstrateVersionAndBounds(GameTestHelper h) {
        var registry = h.getLevel().registryAccess().lookupOrThrow(Registries.BIOME);
        var plains = registry.getOrThrow(ResourceKey.create(Registries.BIOME, Identifier.parse("minecraft:plains")));
        for (String[] spec : List.of(
                new String[] {"alien_river", "alluvial_silt", "clay"},
                new String[] {"mineral_caves", "mineral_crust", "calcite"},
                new String[] {"stormland", "strike_glass", "glass"},
                new String[] {"volcanic", "cooling_crust", "magma_block"})) {
            var biome = registry.getOrThrow(ResourceKey.create(Registries.BIOME, BiomeMaterials.id(spec[0])));
            int total = 0;
            for (int seed = 0; seed < 16; seed++) {
                var chunk = new ProtoChunk(
                        new ChunkPos(0, 0),
                        UpgradeData.EMPTY,
                        h.getLevel(),
                        PalettedContainerFactory.create(h.getLevel().registryAccess()),
                        null);
                chunk.fillBiomesFromNoise((x, y, z, sampler) -> y < 10 ? biome : plains, null);
                chunk.setPersistedStatus(ChunkStatus.BIOMES);
                var host = BiomeMaterials.block(spec[1]).defaultBlockState();
                for (int x = 0; x < 16; x++)
                    for (int z = 0; z < 16; z++) {
                        chunk.setBlockState(new BlockPos(x, 20, z), host, 3);
                        chunk.setBlockState(new BlockPos(x, 80, z), host, 3);
                        chunk.setBlockState(new BlockPos(x, 19, z), Blocks.DIAMOND_ORE.defaultBlockState(), 3);
                    }
                Planet p = new Planet(9980, "Deposits");
                p.generationVersion = 8;
                PlanetHabitatDeposits.generate(chunk, p, seed);
                for (int x = 0; x < 16; x++)
                    for (int z = 0; z < 16; z++)
                        h.assertTrue(chunk.getBlockState(new BlockPos(x, 20, z)).equals(host), "Legacy changed");
                p.generationVersion = 9;
                PlanetHabitatDeposits.generate(chunk, p, seed);
                int changed = 0;
                for (int x = 0; x < 16; x++)
                    for (int z = 0; z < 16; z++) {
                        h.assertTrue(chunk.getBlockState(new BlockPos(x, 80, z)).equals(host), "Surface biome ignored");
                        h.assertTrue(
                                chunk.getBlockState(new BlockPos(x, 19, z)).is(Blocks.DIAMOND_ORE), "Ore overwritten");
                        if (!chunk.getBlockState(new BlockPos(x, 20, z)).equals(host)) {
                            h.assertTrue(x > 0 && x < 15 && z > 0 && z < 15, "Pocket crossed margin");
                            h.assertTrue(
                                    chunk.getBlockState(new BlockPos(x, 20, z))
                                            .is(BuiltInRegistries.BLOCK.getValue(
                                                    Identifier.withDefaultNamespace(spec[2]))),
                                    "Wrong reward");
                            changed++;
                        }
                    }
                h.assertTrue(changed <= 36, "Unbounded deposits");
                total += changed;
            }
            h.assertTrue(total > 0, "No deposits for " + spec[0]);
        }
        h.succeed();
    }
}
