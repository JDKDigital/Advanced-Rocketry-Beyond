package advRocketry.space;

import advRocketry.testing.GameTest;
import advRocketry.testing.GameTestHolder;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

@GameTestHolder("adv_rocketry")
public final class BiomeRevampTests {
    private static Holder<Biome> biome(GameTestHelper h, String id) {
        return h.getLevel()
                .registryAccess()
                .lookupOrThrow(Registries.BIOME)
                .getOrThrow(ResourceKey.create(Registries.BIOME, Identifier.parse(id)));
    }

    @GameTest(template = "empty", timeoutTicks = 400)
    public static void verticalHabitatsRetainLushCavesAndSurviveCodec(GameTestHelper h) {
        Planet p = new Planet(9981, "Habitats");
        p.generationVersion = 2;
        var registry = h.getLevel().registryAccess().lookupOrThrow(Registries.BIOME);
        var source = PlanetBiomeSource.forPlanet(
                List.of(biome(h, "adv_rocketry:alien_forest")), List.of(), 78123, p, registry);
        var ops = h.getLevel().registryAccess().createSerializationContext(NbtOps.INSTANCE);
        var saved = PlanetBiomeSource.CODEC.codec().encodeStart(ops, source).getOrThrow();
        var restored = PlanetBiomeSource.CODEC.codec().parse(ops, saved).getOrThrow();
        Set<String> found = new HashSet<>();
        int rivers = 0;
        for (int x = -2048; x < 2048; x += 64)
            for (int z = -2048; z < 2048; z += 64) {
                int top = (int) PlanetLandforms.height(78123, "temperate", 63, true, x, z);
                for (int y : new int[] {top, top - 40, -44}) {
                    var b = source.getNoiseBiome(x >> 2, y >> 2, z >> 2, null);
                    found.add(b.unwrapKey().orElseThrow().identifier().toString());
                    h.assertTrue(
                            b.equals(restored.getNoiseBiome(x >> 2, y >> 2, z >> 2, null)),
                            "Habitat changed on codec round trip");
                }
                if (source.getNoiseBiome(x >> 2, top >> 2, z >> 2, null).is(BiomeMaterials.id("alien_river"))) {
                    rivers++;
                    h.assertTrue(
                            !source.getNoiseBiome(x >> 2, -11, z >> 2, null).is(BiomeMaterials.id("alien_river")),
                            "River leaked into deep cave");
                    h.assertTrue(top <= p.seaLevel, "River biome has no channel");
                }
            }
        h.assertTrue(
                found.containsAll(List.of(
                        "minecraft:lush_caves",
                        "minecraft:dripstone_caves",
                        "adv_rocketry:root_caverns",
                        "adv_rocketry:fungal_caverns",
                        "adv_rocketry:mineral_caves")),
                "Missing cave habitats: " + found);
        h.assertTrue(rivers > 5, "No connected river field sampled");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void caveToggleAndAirlessHabitats(GameTestHelper h) {
        Planet p = new Planet(9982, "Moon");
        p.atmosphere = 0;
        p.terrain = TerrainType.MOON;
        var registry = h.getLevel().registryAccess().lookupOrThrow(Registries.BIOME);
        var source = PlanetBiomeSource.forPlanet(List.of(biome(h, "adv_rocketry:moon")), List.of(), 5, p, registry);
        h.assertTrue(
                source.possibleBiomes().stream().noneMatch(b -> b.is(Identifier.withDefaultNamespace("lush_caves"))),
                "Lush cave on airless moon");
        p.caves = false;
        source = PlanetBiomeSource.forPlanet(List.of(biome(h, "adv_rocketry:moon")), List.of(), 5, p, registry);
        h.assertTrue(
                source.getNoiseBiome(0, -10, 0, null).is(BiomeMaterials.id("moon")),
                "Disabled caves still select cave biome");
        int cavities = 0;
        for (int x = -256; x < 256; x += 8)
            for (int z = -256; z < 256; z += 8) {
                double closed = PlanetLandforms.density(5, "lunar", 63, true, false, x, 0, z);
                double open = PlanetLandforms.density(5, "lunar", 63, true, true, x, 0, z);
                h.assertTrue(closed > 0, "Cave-off lunar underground is empty");
                if (open < 0) cavities++;
            }
        h.assertTrue(cavities > 10, "Noise caves did not carve chambers/tunnels");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void densityAndGenerationVersionPersist(GameTestHelper h) {
        Planet p = new Planet(9983, "Persistence");
        p.noiseProfile = "volcanic";
        h.assertTrue(
                Planet.load(p.save()).generationVersion == p.generationVersion
                        && Planet.load(p.save()).noiseProfile.equals("volcanic"),
                "Generation settings lost");
        CompoundTag old = p.save();
        old.remove("generation_version");
        h.assertTrue(Planet.load(old).generationVersion == 1, "Existing planet silently upgraded terrain");
        var density = new PlanetDensity(57, "fractured", 63, false, true, "density");
        var different = new PlanetDensity(58, "fractured", 63, false, true, "density");
        boolean distinct = false;
        var ops = h.getLevel().registryAccess().createSerializationContext(NbtOps.INSTANCE);
        var restored = PlanetDensity.CODEC
                .codec()
                .parse(
                        ops,
                        PlanetDensity.CODEC.codec().encodeStart(ops, density).getOrThrow())
                .getOrThrow();
        for (int i = -128; i < 128; i++) {
            var at = new int[] {i, 100, i * 3};
            h.assertTrue(
                    density.compute(at[0], at[1], at[2]) == restored.compute(at[0], at[1], at[2]),
                    "Density not deterministic after reload");
            distinct |= density.compute(at[0], at[1], at[2]) != different.compute(at[0], at[1], at[2]);
        }
        h.assertTrue(distinct, "Independent planet seeds produced identical fields");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void plantsRespectAttachmentsAndFluid(GameTestHelper h) {
        var level = h.getLevel();
        BlockPos at = h.absolutePos(new BlockPos(1, 3, 1));
        level.setBlock(at.below(), Blocks.STONE.defaultBlockState(), 3);
        h.assertTrue(
                !BiomeMaterials.block("fan_fern").defaultBlockState().canSurvive(level, at),
                "Fern survives on bare stone");
        level.setBlock(at.below(), BiomeMaterials.block("rooted_loam").defaultBlockState(), 3);
        h.assertTrue(
                BiomeMaterials.block("fan_fern").defaultBlockState().canSurvive(level, at), "Fern rejects own soil");
        var roots = BiomeMaterials.block("hanging_roots")
                .defaultBlockState()
                .setValue(BlockStateProperties.FACING, Direction.DOWN);
        h.assertTrue(!roots.canSurvive(level, at), "Unattached roots survive");
        level.setBlock(at.above(), Blocks.STONE.defaultBlockState(), 3);
        h.assertTrue(roots.canSurvive(level, at), "Roots reject ceiling");
        h.assertTrue(
                !BiomeMaterials.block("aquatic_frond").defaultBlockState().canSurvive(level, at),
                "Aquatic plant survives dry");
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 2400)
    public static void allProfilesGenerateNativeChunks(GameTestHelper h) {
        String[] profiles = {"temperate", "volcanic", "lunar", "fractured", "cavern"};
        String[] biomes = {"alien_forest", "volcanic", "moon", "crystalchasms", "deepswamp"};
        for (int i = 0; i < profiles.length; i++) {
            Planet p = new Planet(9910 + i, "Generation " + profiles[i]);
            p.noiseProfile = profiles[i];
            p.biomes.add(BiomeMaterials.id(biomes[i]));
            p.structures = false;
            if (i == 2 || i == 3) p.atmosphere = 0;
            if (i == 1) {
                p.temperature = 600;
                p.ocean = Identifier.withDefaultNamespace("lava");
            }
            var level = PlanetRuntime.create(h.getLevel().getServer(), p);
            long start = System.nanoTime();
            for (int x = 0; x < 2; x++)
                for (int z = 0; z < 2; z++) {
                    var chunk = level.getChunk(
                            (h.absolutePos(BlockPos.ZERO).getX() >> 4) + x,
                            (h.absolutePos(BlockPos.ZERO).getZ() >> 4) + z);
                    h.assertTrue(!chunk.isEmpty(), "Generated empty chunk for " + profiles[i]);
                }
            System.out.println(
                    "AR_BIOME_BENCH " + profiles[i] + " 4 chunks " + (System.nanoTime() - start) / 1000000 + "ms");
        }
        h.succeed();
    }
}
