package advRocketry.space;

import advRocketry.AdvancedRocketryConfig;
import advRocketry.processing.AlienSaplingBlock;
import advRocketry.processing.ProcessingRegistry;
import advRocketry.testing.GameTest;
import advRocketry.testing.GameTestHolder;
import advRocketry.util.IdOrTag;
import java.util.Random;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;

@GameTestHolder("adv_rocketry")
public final class PlanetTests {

    @GameTest(template = "empty", timeoutTicks = 1200)
    public static void planetStateAndTerrain(GameTestHelper helper) {
        ServerLevel overworld = helper.getLevel();
        var server = overworld.getServer();
        GalaxyData galaxy = GalaxyData.get(server);
        helper.assertTrue(
                AdvancedRocketryConfig.orePerChunk("tin", false) == 10
                        && AdvancedRocketryConfig.orePerChunk("copper", true) == 10
                        && AdvancedRocketryConfig.oreClumpSize("tin") == 6
                        && AdvancedRocketryConfig.orePerChunk("dilithium", true) == 10
                        && AdvancedRocketryConfig.orePerChunk("iridium", false) == 0,
                "Original ore generation defaults changed");
        for (String ore : new String[] {"tin", "aluminum", "titanium", "dilithium", "iridium"}) {
            var id = Identifier.fromNamespaceAndPath("adv_rocketry", ore + "_ore");
            helper.assertTrue(
                    BuiltInRegistries.FEATURE.containsKey(id),
                    "Configurable overworld ore feature did not register: " + ore);
            var placed = server.registryAccess()
                    .lookupOrThrow(Registries.PLACED_FEATURE)
                    .getValue(id);
            helper.assertTrue(
                    placed != null
                            && placed.feature().value().feature() instanceof OreWorldgen.ConfigurableOre
                            && placed.placement().getFirst() instanceof OreWorldgen.ConfigurableCount,
                    "Overworld ore feature does not use its configurable count and size: " + ore);
        }
        GalaxyData restored =
                GalaxyData.load(galaxy.save(new CompoundTag(), server.registryAccess()), server.registryAccess());
        helper.assertTrue(
                restored.planets.size() == galaxy.planets.size(), "Planet state did not survive serialization");
        boolean reachedMoon = galaxy.reachedMoon, reachedWarp = galaxy.reachedWarp;
        galaxy.reachedMoon = true;
        galaxy.reachedWarp = true;
        GalaxyData milestones =
                GalaxyData.load(galaxy.save(new CompoundTag(), server.registryAccess()), server.registryAccess());
        helper.assertTrue(
                milestones.reachedMoon && milestones.reachedWarp, "First-flight progression was not persisted");
        galaxy.reachedMoon = reachedMoon;
        galaxy.reachedWarp = reachedWarp;
        galaxy.setDirty();
        Planet moon = restored.planets.get(1);
        helper.assertTrue(
                PlanetDecorations.geodeOrePalette(moon).size() == 5, "The original geode ore palette is incomplete");
        moon.geodeOres.add(IdOrTag.of("adv_rocketry:dilithium_ore"));
        helper.assertTrue(
                PlanetDecorations.geodeOrePalette(moon).stream()
                        .anyMatch(state -> state.is(ProcessingRegistry.part("dilithium_ore"))),
                "Planet-specific geode ore was ignored");
        helper.assertTrue(moon.parent == 0 && moon.atmosphere == 0 && !moon.breathable(), "Luna properties changed");
        Planet airless = new Planet(1001, "Biome Rules Test");
        airless.generationVersion = 1;
        airless.atmosphere = 0;
        GalaxyData.selectBiomes(airless, new Random(1));
        helper.assertTrue(
                airless.biomes.contains(Identifier.fromNamespaceAndPath("adv_rocketry", "moon"))
                        && airless.biomes.contains(Identifier.fromNamespaceAndPath("adv_rocketry", "moondark")),
                "Airless planets did not receive both original regolith biomes");
        boolean foundHighPressure = false;
        for (int seed = 0; seed < 20; seed++) {
            Planet dense = new Planet(1100 + seed, "Dense Biome Rules Test");
            dense.generationVersion = 1;
            dense.atmosphere = 250;
            dense.temperature = 300;
            GalaxyData.selectBiomes(dense, new Random(seed));
            if (dense.biomes.contains(Identifier.fromNamespaceAndPath("adv_rocketry", "stormland"))) {
                foundHighPressure = dense.biomes.contains(Identifier.fromNamespaceAndPath("adv_rocketry", "deepswamp"));
                break;
            }
        }
        helper.assertTrue(
                foundHighPressure, "High-pressure planets never received the original stormland and deep swamp biomes");
        ServerLevel moonLevel = PlanetRuntime.create(server, moon);
        helper.assertTrue(
                !moonLevel
                        .environmentAttributes()
                        .getValue(EnvironmentAttributes.BED_RULE, BlockPos.ZERO)
                        .explodes(),
                "Planetary beds must allow the atmosphere-aware sleep event to decide safety");
        helper.assertTrue(
                !PlanetRespawn.allowed(moonLevel, moon, new BlockPos(0, 80, 0)),
                "Default settings should not allow respawning in lunar vacuum");
        helper.assertTrue(
                PlanetRuntime.create(server, moon) == moonLevel, "Creating a planet twice replaced its level");
        var generator = moonLevel.getChunkSource().getGenerator();
        var ops = RegistryOps.create(NbtOps.INSTANCE, server.registryAccess());
        var encoded = ChunkGenerator.CODEC.encodeStart(ops, generator).getOrThrow();
        helper.assertTrue(
                ChunkGenerator.CODEC.parse(ops, encoded).getOrThrow() instanceof PlanetTerrain,
                "Planet generator codec round trip failed");
        var moonChunk = moonLevel.getChunk(0, 0);
        helper.assertTrue(
                moonChunk.getHeight(Heightmap.Types.WORLD_SURFACE, 8, 8) > moonLevel.getMinY(),
                "Moon terrain is empty");
        ServerLevel space = PlanetRuntime.create(server, restored.planets.get(GalaxyData.SPACE_ID));
        var spaceChunk = space.getChunk(0, 0);
        helper.assertTrue(spaceChunk.getSections().length > 0, "Space chunk has no sections");
        for (var section : spaceChunk.getSections()) helper.assertTrue(section.hasOnlyAir(), "Space generated terrain");
        helper.assertTrue(
                server.registryAccess()
                        .lookupOrThrow(Registries.DIMENSION_TYPE)
                        .containsKey(space.dimensionTypeRegistration()
                                .unwrapKey()
                                .orElseThrow()
                                .identifier()),
                "Space dimension type was not registered");
        for (String biome : new String[] {
            "moon", "moondark", "alien_forest", "hotdryrock", "space", "stormland",
            "crystalchasms", "deepswamp", "marsh", "oceanspires", "volcanic", "volcanicbarren"
        })
            helper.assertTrue(
                    server.registryAccess()
                            .lookupOrThrow(Registries.BIOME)
                            .containsKey(Identifier.fromNamespaceAndPath("adv_rocketry", biome)),
                    "Original biome is missing: " + biome);
        Planet forest = new Planet(997, "Alien Forest Test");
        forest.generationVersion = 1;
        forest.biomes.add(Identifier.fromNamespaceAndPath("adv_rocketry", "alien_forest"));
        ServerLevel forestLevel = PlanetRuntime.create(server, forest);
        var forestChunk = forestLevel.getChunk(0, 0);
        var forestKey =
                ResourceKey.create(Registries.BIOME, Identifier.fromNamespaceAndPath("adv_rocketry", "alien_forest"));
        helper.assertTrue(
                forestChunk.getNoiseBiome(2, 16, 2).is(forestKey), "Alien forest did not survive planet generation");
        BlockPos saplingPos = new BlockPos(8, 200, 8);
        forestLevel.setBlock(saplingPos.below(), Blocks.DIRT.defaultBlockState(), 3);
        AlienSaplingBlock sapling = (AlienSaplingBlock) ProcessingRegistry.part("alien_sapling");
        forestLevel.setBlock(saplingPos, sapling.defaultBlockState(), 3);
        sapling.performBonemeal(
                forestLevel, RandomSource.create(42), saplingPos, forestLevel.getBlockState(saplingPos));
        helper.assertTrue(
                forestLevel.getBlockState(saplingPos).getValue(AlienSaplingBlock.STAGE) == 1,
                "Alien sapling skipped its first growth stage");
        sapling.performBonemeal(
                forestLevel, RandomSource.create(42), saplingPos, forestLevel.getBlockState(saplingPos));
        helper.assertTrue(
                forestLevel.getBlockState(saplingPos).is(ProcessingRegistry.part("alien_log")),
                "Alien sapling did not grow a lightwood trunk");
        helper.assertTrue(
                forestLevel.getBlockState(saplingPos.above(10)).hasProperty(RotatedPillarBlock.AXIS),
                "Alien trunk lost its log axis state");
        helper.assertTrue(
                ProcessingRegistry.part("alien_planks").defaultBlockState().getLightEmission() == 15,
                "Original lightwood planks lost their light emission");
        helper.assertTrue(
                ProcessingRegistry.part("alien_leaves").defaultBlockState().getLightEmission() == 8,
                "Original lightwood leaves lost their light emission");
        Planet spires = new Planet(998, "Ocean Spires Test");
        spires.generationVersion = 1;
        spires.biomes.add(Identifier.fromNamespaceAndPath("adv_rocketry", "oceanspires"));
        ServerLevel spireLevel = PlanetRuntime.create(server, spires);
        var spireChunk = spireLevel.getChunk(0, 0);
        var spireKey =
                ResourceKey.create(Registries.BIOME, Identifier.fromNamespaceAndPath("adv_rocketry", "oceanspires"));
        helper.assertTrue(
                spireChunk.getNoiseBiome(2, 16, 2).is(spireKey),
                "Ocean spires biome did not survive planet generation");
        Planet marsh = new Planet(999, "Marsh Test");
        marsh.generationVersion = 1;
        marsh.biomes.add(Identifier.fromNamespaceAndPath("adv_rocketry", "marsh"));
        ServerLevel marshLevel = PlanetRuntime.create(server, marsh);
        helper.assertTrue(
                marshLevel
                        .getChunk(0, 0)
                        .getNoiseBiome(2, 16, 2)
                        .is(ResourceKey.create(
                                Registries.BIOME, Identifier.fromNamespaceAndPath("adv_rocketry", "marsh"))),
                "Marsh biome did not survive planet generation");
        helper.succeed();
    }
}
