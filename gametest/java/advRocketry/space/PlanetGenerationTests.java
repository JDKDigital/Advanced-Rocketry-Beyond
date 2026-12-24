package advRocketry.space;

import advRocketry.testing.GameTest;
import advRocketry.testing.GameTestHolder;
import advRocketry.util.IdOrTag;
import com.google.gson.JsonElement;
import com.mojang.serialization.JsonOps;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.random.WeightedList;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.FixedBiomeSource;
import net.minecraft.world.level.biome.MobSpawnSettings;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.dimension.BuiltinDimensionTypes;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.SurfaceRules;
import net.neoforged.neoforge.event.level.LevelEvent;

@GameTestHolder("adv_rocketry")
public final class PlanetGenerationTests {
    private static Holder<Biome> biome(GameTestHelper helper, String id) {
        return helper.getLevel()
                .registryAccess()
                .lookupOrThrow(Registries.BIOME)
                .getOrThrow(ResourceKey.create(Registries.BIOME, Identifier.parse(id)));
    }

    @GameTest(template = "empty")
    public static void generationFieldsLoadFromDefinitionsAndSurviveSave(GameTestHelper helper) {
        GalaxyData galaxy =
                OreTests.galaxy(Map.of("test:star", "{\"name\": \"Star\"}"), Map.of("test:planet", """
                {"name": "Planet", "star": "test:star",
                 "cave_biomes": ["minecraft:dripstone_caves", "adv_rocketry:mineral_caves"],
                 "river_biome": "minecraft:river", "frozen_river_biome": "minecraft:frozen_river",
                 "surface_rules": "minecraft:nether",
                 "excluded_features": ["minecraft:ore_granite_upper", "#test:features"],
                 "excluded_spawns": ["minecraft:zombie", "#minecraft:skeletons"],
                 "ores": [{"block": "minecraft:iron_ore", "min_height": -60, "max_height": 60,
                           "size": 8, "count": 10, "deepslate_block": "minecraft:deepslate_iron_ore",
                           "filler_block": "minecraft:raw_iron_block"}]}
                """), 42L);
        Planet planet = Planet.load(OreTests.byDefinition(galaxy, "test:planet").save());
        helper.assertTrue(
                planet.caveBiomes.equals(List.of(
                                Identifier.withDefaultNamespace("dripstone_caves"), BiomeMaterials.id("mineral_caves")))
                        && Identifier.withDefaultNamespace("river").equals(planet.riverBiome)
                        && Identifier.withDefaultNamespace("frozen_river").equals(planet.frozenRiverBiome)
                        && Identifier.withDefaultNamespace("nether").equals(planet.surfaceRules),
                "Cave biomes, river biomes or surface rules were lost from the definition or the save");
        helper.assertTrue(
                planet.excludedFeatures.equals(
                                List.of(IdOrTag.of("minecraft:ore_granite_upper"), IdOrTag.of("#test:features")))
                        && planet.excludedSpawns.equals(
                                List.of(IdOrTag.of("minecraft:zombie"), IdOrTag.of("#minecraft:skeletons"))),
                "Excluded features or spawns were lost from the definition or the save");
        var ore = planet.ores.getFirst();
        helper.assertTrue(
                ore.deepslateBlock().equals(Optional.of(Identifier.withDefaultNamespace("deepslate_iron_ore")))
                        && ore.fillerBlock().equals(Optional.of(Identifier.withDefaultNamespace("raw_iron_block"))),
                "Ore variants were lost from the definition or the save");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void surfaceRulesFollowTheBiomesDimension(GameTestHelper helper) {
        var registries = helper.getLevel().registryAccess();
        var theVoid = biome(helper, "minecraft:the_void");
        var plains = biome(helper, "minecraft:plains");
        var voidDimension = new LevelStem(
                registries.lookupOrThrow(Registries.DIMENSION_TYPE).getOrThrow(BuiltinDimensionTypes.NETHER),
                new NoiseBasedChunkGenerator(
                        new FixedBiomeSource(theVoid),
                        registries.lookupOrThrow(Registries.NOISE_SETTINGS).getOrThrow(NoiseGeneratorSettings.NETHER)));
        var nether = surface(
                helper,
                PlanetBiomeSurfaces.rules(
                        registries, null, List.of(biome(helper, "minecraft:crimson_forest")), List.of()));
        var overworld = surface(helper, PlanetBiomeSurfaces.rules(registries, null, List.of(plains), List.of()));
        helper.assertTrue(!nether.equals(overworld), "The Nether and Overworld surfaces are identical");
        helper.assertTrue(
                surface(helper, PlanetBiomeSurfaces.rules(registries, null, List.of(theVoid), List.of(voidDimension)))
                        .equals(nether),
                "A biome did not take the surfaces of the dimension it generates in");
        helper.assertTrue(
                surface(helper, PlanetBiomeSurfaces.rules(registries, null, List.of(theVoid), List.of()))
                        .equals(overworld),
                "A biome from no dimension did not fall back to its tag's surfaces");
        helper.assertTrue(
                surface(
                                helper,
                                PlanetBiomeSurfaces.rules(
                                        registries,
                                        Identifier.withDefaultNamespace("nether"),
                                        List.of(plains),
                                        List.of()))
                        .equals(nether),
                "surface_rules did not override the biome's own surfaces");
        helper.assertTrue(
                surface(
                                helper,
                                PlanetBiomeSurfaces.rules(
                                        registries, Identifier.parse("test:missing"), List.of(plains), List.of()))
                        .equals(overworld),
                "Unknown surface_rules did not fall back to the biome's own surfaces");
        helper.succeed();
    }

    private static JsonElement surface(GameTestHelper helper, List<SurfaceRules.RuleSource> rules) {
        var ops = helper.getLevel().registryAccess().createSerializationContext(JsonOps.INSTANCE);
        return SurfaceRules.RuleSource.CODEC
                .encodeStart(ops, rules.getFirst())
                .getOrThrow()
                .getAsJsonObject()
                .get("then_run");
    }

    @GameTest(template = "empty")
    public static void caveAndRiverBiomesReplaceProfileDefaults(GameTestHelper helper) {
        Planet planet = new Planet(9984, "Custom habitats");
        planet.caveBiomes.addAll(
                List.of(Identifier.withDefaultNamespace("dripstone_caves"), BiomeMaterials.id("mineral_caves")));
        planet.riverBiome = Identifier.withDefaultNamespace("river");
        var registry = helper.getLevel().registryAccess().lookupOrThrow(Registries.BIOME);
        var possible = PlanetBiomeSource.forPlanet(
                        List.of(biome(helper, "adv_rocketry:alien_forest")), List.of(), 78123, planet, registry)
                .possibleBiomes();
        helper.assertTrue(
                possible.stream().anyMatch(b -> b.is(Identifier.withDefaultNamespace("dripstone_caves")))
                        && possible.stream().anyMatch(b -> b.is(BiomeMaterials.id("mineral_caves")))
                        && possible.stream().noneMatch(b -> b.is(Identifier.withDefaultNamespace("lush_caves")))
                        && possible.stream().noneMatch(b -> b.is(BiomeMaterials.id("root_caverns"))),
                "Cave biomes did not replace the profile's caves: " + possible);
        helper.assertTrue(
                possible.stream().anyMatch(b -> b.is(Identifier.withDefaultNamespace("river")))
                        && possible.stream().noneMatch(b -> b.is(BiomeMaterials.id("alien_river"))),
                "River biome did not replace alien_river: " + possible);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void excludedFeaturesLeaveOnlyThePlanet(GameTestHelper helper) {
        Planet planet = new Planet(9985, "Excluded features");
        planet.excludedFeatures.add(IdOrTag.of("minecraft:ore_granite_upper"));
        var plains = biome(helper, "minecraft:plains");
        var settings = PlanetOres.settings(planet).apply(plains);
        var features = helper.getLevel().registryAccess().lookupOrThrow(Registries.PLACED_FEATURE);
        var granite = features.getValue(Identifier.withDefaultNamespace("ore_granite_upper"));
        var diorite = features.getValue(Identifier.withDefaultNamespace("ore_diorite_upper"));
        helper.assertTrue(
                !settings.hasFeature(granite) && settings.hasFeature(diorite),
                "The planet kept an excluded feature or lost one it did not exclude");
        helper.assertTrue(
                plains.value().getGenerationSettings().hasFeature(granite),
                "Excluding a feature on the planet removed it from the biome itself");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 1200)
    public static void planetSpawnsAddMonstersAndExcludeBiomeMobs(GameTestHelper helper) {
        Planet planet = new Planet(9986, "Spawn rules");
        planet.spawns.add(new PlanetSpawns.Entry(Identifier.withDefaultNamespace("husk"), 50, 1, 2, new CompoundTag()));
        planet.excludedSpawns.add(IdOrTag.of("minecraft:zombie"));
        planet.excludedSpawns.add(IdOrTag.of("#minecraft:skeletons"));
        var server = helper.getLevel().getServer();
        GalaxyData.get(server).planets.put(planet.id, planet);
        var level = PlanetRuntime.create(server, planet);
        var biomeSpawns = WeightedList.<MobSpawnSettings.SpawnerData>builder()
                .add(new MobSpawnSettings.SpawnerData(EntityType.ZOMBIE, 1, 2), 100)
                .add(new MobSpawnSettings.SpawnerData(EntityType.SKELETON, 1, 2), 100)
                .add(new MobSpawnSettings.SpawnerData(EntityType.CREEPER, 1, 2), 100)
                .build();
        var event = new LevelEvent.PotentialSpawns(level, MobCategory.MONSTER, new BlockPos(8, 100, 8), biomeSpawns);
        PlanetSpawns.potential(event);
        var types = event.getSpawnerDataList().stream()
                .map(spawner -> spawner.value().type())
                .toList();
        helper.assertTrue(
                types.size() == 2 && types.contains(EntityType.CREEPER) && types.contains(EntityType.HUSK),
                "Monster spawns were not added, or excluded biome mobs remained: " + types);
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 1200)
    public static void oreFillerVariantReplacesTheFillerBlock(GameTestHelper helper) {
        Planet planet = new Planet(9987, "Ore variants");
        planet.filler = Identifier.withDefaultNamespace("sandstone");
        planet.ores.add(new PlanetOres.Entry(
                Identifier.withDefaultNamespace("diamond_ore"),
                10,
                40,
                48,
                80,
                Optional.empty(),
                Optional.of(Identifier.withDefaultNamespace("emerald_ore"))));
        var level = PlanetRuntime.create(helper.getLevel().getServer(), planet);
        var chunk = level.getChunk(0, 0);
        int emeralds = 0, diamonds = 0;
        for (int x = 0; x < 16; x++)
            for (int z = 0; z < 16; z++)
                for (int y = 10; y < 40; y++) {
                    var state = chunk.getBlockState(new BlockPos(x, y, z));
                    if (state.is(Blocks.EMERALD_ORE)) emeralds++;
                    if (state.is(Blocks.DIAMOND_ORE)) diamonds++;
                }
        helper.assertTrue(
                emeralds > 0 && diamonds == 0,
                "The filler variant did not replace the ore in the planet's filler: " + emeralds + " emerald, "
                        + diamonds + " diamond");
        helper.succeed();
    }
}
