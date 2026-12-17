package advRocketry.space;

import advRocketry.AdvancedRocketryConfig;
import advRocketry.ModTags;
import advRocketry.TestTags;
import advRocketry.processing.AlienSaplingBlock;
import advRocketry.processing.ProcessingFluids;
import advRocketry.processing.ProcessingRegistry;
import advRocketry.rocket.RocketRegistry;
import advRocketry.testing.Beds;
import advRocketry.testing.GameTest;
import advRocketry.testing.GameTestHolder;
import advRocketry.testing.TestPlayers;
import advRocketry.util.IdOrTag;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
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
import net.minecraft.world.clock.WorldClocks;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BonemealSource;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.level.saveddata.WeatherData;
import net.minecraft.world.phys.Vec3;

@GameTestHolder("adv_rocketry")
public final class PlanetTests {
    @GameTest(template = "empty")
    public static void unknownDimensionsDoNotInheritEarthSolarPower(GameTestHelper helper) {
        var nether = helper.getLevel().getServer().getLevel(Level.NETHER);
        helper.assertTrue(nether != null, "Nether unavailable");
        helper.assertTrue(
                GalaxyData.get(nether.getServer()).find(nether) == null, "Test needs an unregistered dimension");
        helper.assertTrue(
                SolarPower.perPanel(nether, BlockPos.ZERO) == 0, "Unregistered dimension inherited Earth insolation");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 400)
    public static void planetDayChangesPersistWithoutChangingOtherWorlds(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        var galaxy = GalaxyData.get(server);
        var planet = new Planet(8101, "Local clock");
        planet.rotationPeriod = 48000;
        galaxy.planets.put(planet.id, planet);
        galaxy.setDirty();
        var level = PlanetRuntime.create(server, planet);
        var clocks = server.clockManager();
        var clock = level.dimensionType().defaultClock().orElseThrow();
        var overworldClock = server.registryAccess().get(WorldClocks.OVERWORLD).orElseThrow();
        helper.assertTrue(!clock.is(WorldClocks.OVERWORLD), "Planet shares the overworld clock");
        var visitor = TestPlayers.join(server, level, "planet-clock-test");
        visitor.player()
                .teleport(new TeleportTransition(
                        level, new Vec3(0.5, 120, 0.5), Vec3.ZERO, 0, 0, TeleportTransition.DO_NOTHING));
        long[] syncedAt = {-1};
        long[] morning = {0};
        long[] overworldBefore = {clocks.getInstance(overworldClock).totalTicks()};
        helper.startSequence()
                .thenWaitUntil(() -> {
                    helper.assertTrue(level.getGameTime() % 20 == 0, "Waiting for a planet clock sync tick");
                    PlanetClock.tick(level, planet, () -> {});
                    helper.assertTrue(
                            clocks.getInstance(clock).rate() == .5f,
                            "Client clock rate does not match the planet's rotation period");
                    double expected = (clocks.getInstance(overworldClock).totalTicks()
                                    + (double)
                                            clocks.getInstance(overworldClock).partialTick())
                            * .5;
                    helper.assertTrue(
                            Math.abs(clocks.getInstance(clock).totalTicks() - expected) <= 25,
                            "Planet clock did not follow the overworld at its own rotation rate");
                    syncedAt[0] = level.getGameTime();
                })
                .thenExecute(() -> {
                    morning[0] = (clocks.getInstance(clock).totalTicks() / 24000 + 1) * 24000;
                    clocks.setTotalTicks(clock, morning[0]);
                })
                .thenWaitUntil(() -> {
                    helper.assertTrue(
                            level.getGameTime() % 20 == 0 && level.getGameTime() > syncedAt[0],
                            "Waiting for the next planet clock sync tick");
                    PlanetClock.tick(level, planet, () -> {});
                    helper.assertTrue(planet.dayTimeOffset != 0, "Clock change was not stored on the planet");
                    helper.assertTrue(
                            Math.abs(clocks.getInstance(clock).totalTicks() - morning[0]) <= 25,
                            "Sleep did not advance local time");
                    helper.assertTrue(
                            clocks.getInstance(overworldClock).totalTicks() - overworldBefore[0] < 200,
                            "Changed overworld time");
                    var loaded = Planet.load(planet.save());
                    helper.assertTrue(
                            loaded.dayTimeOffset == planet.dayTimeOffset, "Local clock offset lost after reload");
                })
                .thenExecute(visitor::close)
                .thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = 400)
    public static void sleepingOnAPlanetSkipsToItsMorning(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        var galaxy = GalaxyData.get(server);
        var planet = new Planet(8102, "Sleep clock");
        planet.rotationPeriod = 48000;
        planet.atmosphere = 100;
        planet.temperature = 286;
        planet.oxygen = true;
        galaxy.planets.put(planet.id, planet);
        galaxy.setDirty();
        var level = PlanetRuntime.create(server, planet);
        var clocks = server.clockManager();
        var clock = level.dimensionType().defaultClock().orElseThrow();
        var visitor = TestPlayers.join(server, level, "planet-sleep-test");
        var player = visitor.player();
        var head = new BlockPos(2000, 180, 2000);
        long[] night = {0};
        helper.startSequence()
                .thenWaitUntil(() -> {
                    helper.assertTrue(level.getGameTime() % 20 == 0, "Waiting for a planet clock sync tick");
                    PlanetClock.tick(level, planet, () -> {});
                })
                .thenExecute(() -> {
                    night[0] = (clocks.getInstance(clock).totalTicks() / 24000 + 1) * 24000 + 18000;
                    clocks.setTotalTicks(clock, night[0]);
                    level.updateSkyBrightness();
                    for (int x = 1998; x <= 2003; x++)
                        for (int z = 1998; z <= 2003; z++) {
                            level.setBlock(new BlockPos(x, 179, z), Blocks.IRON_BLOCK.defaultBlockState(), 2);
                            for (int y = 180; y <= 183; y++)
                                level.setBlock(new BlockPos(x, y, z), Blocks.AIR.defaultBlockState(), 2);
                        }
                    level.setBlock(
                            head.south(),
                            Blocks.BED
                                    .pick(DyeColor.RED)
                                    .defaultBlockState()
                                    .setValue(BedBlock.FACING, Direction.NORTH)
                                    .setValue(BedBlock.PART, BedPart.FOOT),
                            2);
                    level.setBlock(
                            head,
                            Blocks.BED
                                    .pick(DyeColor.RED)
                                    .defaultBlockState()
                                    .setValue(BedBlock.FACING, Direction.NORTH)
                                    .setValue(BedBlock.PART, BedPart.HEAD),
                            2);
                    player.teleport(new TeleportTransition(
                            level, new Vec3(2001.5, 180, 2000.5), Vec3.ZERO, 0, 0, TeleportTransition.DO_NOTHING));
                    helper.assertTrue(
                            Beds.sleep(player, head).right().isPresent(), "Planet bed rejected sleep at night");
                    for (int tick = 0; tick < 100; tick++) player.doTick();
                    helper.assertTrue(player.isSleepingLongEnough(), "Test player did not reach deep sleep");
                })
                .thenWaitUntil(() -> {
                    helper.assertTrue(!player.isSleeping(), "Planet did not wake the sleeping player");
                    long now = clocks.getInstance(clock).totalTicks();
                    helper.assertTrue(
                            now > night[0] && now % 24000 < 1000,
                            "Sleeping did not move the planet clock to its morning, clock is at " + now % 24000);
                })
                .thenExecute(visitor::close)
                .thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void planetsFollowServerWeatherWithoutAdvancingIt(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        var galaxy = GalaxyData.get(server);
        var planet = new Planet(8103, "Weather follower");
        planet.atmosphere = 100;
        planet.temperature = 286;
        planet.oxygen = true;
        galaxy.planets.put(planet.id, planet);
        galaxy.setDirty();
        var level = PlanetRuntime.create(server, planet);
        var weather = server.getWeatherData();
        helper.assertTrue(level.getWeatherData() != weather, "Planet level writes to the server weather timers");
        var storm = new WeatherData(0, 40, 40, true, true);
        var local = new WeatherData();
        PlanetWeather.follow(storm, local, planet);
        helper.assertTrue(
                local.isRaining() && !local.isThundering(), "Breathable planet did not follow the server rain");
        helper.assertTrue(
                local.getClearWeatherTime() == 0 && local.getRainTime() > 24000 && local.getThunderTime() > 24000,
                "Planet weather can flip on its own timers");
        planet.atmosphere = 0;
        PlanetWeather.follow(storm, local, planet);
        helper.assertTrue(!local.isRaining() && !local.isThundering(), "Vacuum planet has weather");
        planet.atmosphere = 100;
        int[] clear = {weather.getClearWeatherTime()};
        long[] started = {0};
        helper.startSequence()
                .thenExecute(() -> {
                    weather.setClearWeatherTime(100000);
                    started[0] = server.overworld().getGameTime();
                    server.getGameRules().set(GameRules.ADVANCE_WEATHER, true, server);
                })
                .thenIdle(40)
                .thenExecute(() -> {
                    server.getGameRules().set(GameRules.ADVANCE_WEATHER, false, server);
                    long elapsed = server.overworld().getGameTime() - started[0];
                    int spent = 100000 - weather.getClearWeatherTime();
                    weather.setClearWeatherTime(clear[0]);
                    helper.assertTrue(
                            Math.abs(spent - elapsed) <= 1,
                            "Weather timer advanced " + spent + " ticks in " + elapsed + " game ticks");
                })
                .thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void emptyPlanetsKeepTheirClockInStep(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        var galaxy = GalaxyData.get(server);
        var planet = new Planet(8104, "Empty clock");
        planet.rotationPeriod = 48000;
        planet.dayTimeOffset = 5000;
        galaxy.planets.put(planet.id, planet);
        galaxy.setDirty();
        var level = PlanetRuntime.create(server, planet);
        var clocks = server.clockManager();
        var clock = level.dimensionType().defaultClock().orElseThrow();
        var overworldClock = server.registryAccess().get(WorldClocks.OVERWORLD).orElseThrow();
        helper.assertTrue(level.players().isEmpty(), "Test planet has players");
        helper.assertTrue(clocks.getInstance(clock).rate() == .5f, "New planet did not set its clock rate");
        helper.assertTrue(
                Math.abs(clocks.getInstance(clock).totalTicks()
                                - (clocks.getInstance(overworldClock).totalTicks() * .5 + 5000))
                        <= 25,
                "New planet did not set its local time");
        long moved = clocks.getInstance(clock).totalTicks() + 6000;
        long[] changedAt = {0};
        helper.startSequence()
                .thenExecute(() -> {
                    clocks.setTotalTicks(clock, moved);
                    changedAt[0] = level.getGameTime();
                })
                .thenWaitUntil(() -> {
                    helper.assertTrue(level.getGameTime() >= changedAt[0] + 40, "Waiting for two clock sync ticks");
                    helper.assertTrue(
                            planet.dayTimeOffset > 10000 && planet.dayTimeOffset < 12000,
                            "Time change on an empty planet was not stored, offset is " + planet.dayTimeOffset);
                    helper.assertTrue(
                            clocks.getInstance(clock).totalTicks() >= moved
                                    && clocks.getInstance(clock).totalTicks() < moved + 200,
                            "Empty planet lost its time change");
                })
                .thenSucceed();
    }

    @GameTest(template = "empty")
    public static void everyDefaultPlanetGetsItsOwnClock(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        var definitions = GalaxyDefinitions.Definitions.of(server.registryAccess());
        for (long seed = 0; seed < 32; seed++) {
            long surfaces = GalaxyDefinitions.create(definitions, seed).planets.values().stream()
                    .filter(Planet::landable)
                    .count();
            helper.assertTrue(
                    surfaces <= PlanetClock.SLOTS,
                    "Default galaxy for seed " + seed + " has " + surfaces + " surfaces for " + PlanetClock.SLOTS
                            + " planet clocks");
        }
        var clockRegistry = server.registryAccess().lookupOrThrow(Registries.WORLD_CLOCK);
        var typeRegistry = server.registryAccess().lookupOrThrow(Registries.DIMENSION_TYPE);
        Set<Integer> claimed = new HashSet<>();
        Set<Object> clocks = new HashSet<>();
        for (int planet = 0; planet < PlanetClock.SLOTS; planet++) {
            int slot = PlanetClock.leastUsed(claimed);
            helper.assertTrue(claimed.add(slot), "Clock slot " + slot + " was handed out twice while others were free");
            var id = Identifier.fromNamespaceAndPath("adv_rocketry", PlanetClock.typeName(slot));
            var type = typeRegistry.getOrThrow(ResourceKey.create(Registries.DIMENSION_TYPE, id));
            var clock = type.value().defaultClock().orElseThrow();
            helper.assertTrue(
                    clock.is(clockRegistry.getOrThrow(ResourceKey.create(Registries.WORLD_CLOCK, id))),
                    "Dimension type " + id + " does not use its own clock");
            helper.assertTrue(clocks.add(clock), "Clock of " + id + " is used by another dimension type");
        }
        helper.assertTrue(!PlanetClock.yields(true, false), "Occupied planet did not take over an idle shared clock");
        helper.assertTrue(PlanetClock.yields(true, true), "Occupied planet took a shared clock from an occupied one");
        helper.assertTrue(PlanetClock.yields(false, false), "Empty planet took over a shared clock");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void originalAtmospherePressureBoundaries(GameTestHelper helper) {
        Planet planet = new Planet(81, "Atmosphere classes");
        planet.temperature = 286;
        planet.oxygen = true;
        for (int density : new int[] {25, 26, 75, 76, 200, 201, 800, 801}) {
            planet.atmosphere = density;
            boolean expectedBreathable = density >= 76 && density <= 200;
            helper.assertTrue(
                    planet.breathable() == expectedBreathable,
                    "Incorrect breathability at atmosphere density " + density);
        }
        planet.atmosphere = 100;
        planet.temperature = 175;
        helper.assertTrue(planet.breathable(), "A cold planet with normal air was treated as an airless world");
        planet.temperature = 451;
        helper.assertTrue(!planet.breathable(), "Very hot air was treated as breathable");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void gasGiantDefaultsFollowGravityRanges(GameTestHelper helper) {
        List<Identifier> heavy = GasGiantGases.select(1.5f, new Random(7));
        List<Identifier> light = GasGiantGases.select(1f, new Random(7));
        Planet giant = new Planet(123, "Gas Test");
        giant.gases.add(Identifier.fromNamespaceAndPath("adv_rocketry", "hydrogen"));
        helper.assertTrue(GasGiantGases.harvestable(giant).size() == 1, "Empty harvestable_gases tag added gases");
        try (var tag = TestTags.add(
                BuiltInRegistries.FLUID,
                ModTags.HARVESTABLE_GASES,
                ProcessingFluids.DEFINITIONS.get("methane").source.get().builtInRegistryHolder(),
                Fluids.WATER.builtInRegistryHolder(),
                ProcessingFluids.DEFINITIONS.get("hydrogen").source.get().builtInRegistryHolder())) {
            List<Identifier> harvestable = GasGiantGases.harvestable(giant);
            helper.assertTrue(
                    harvestable.size() == 3
                            && harvestable.get(1).getPath().equals("methane")
                            && harvestable.get(2).equals(Identifier.withDefaultNamespace("water")),
                    "harvestable_gases tag did not add fluids without duplicates");
        }
        helper.assertTrue(
                heavy.contains(Identifier.fromNamespaceAndPath("adv_rocketry", "hydrogen"))
                        && !heavy.contains(Identifier.fromNamespaceAndPath("adv_rocketry", "nitrogen")),
                "High-gravity giants did not use the original gas range");
        helper.assertTrue(
                light.contains(Identifier.fromNamespaceAndPath("adv_rocketry", "oxygen"))
                        && light.contains(Identifier.fromNamespaceAndPath("adv_rocketry", "nitrogen")),
                "Low-gravity giants did not include oxygen and nitrogen");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void terraformerChangesLoadedBiomeColumn(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        var desert = level.registryAccess()
                .lookupOrThrow(Registries.BIOME)
                .getOrThrow(ResourceKey.create(Registries.BIOME, Identifier.parse("minecraft:desert")));
        BlockPos origin = helper.absolutePos(BlockPos.ZERO);
        int x = Math.floorDiv(origin.getX(), 4) * 4;
        int z = Math.floorDiv(origin.getZ(), 4) * 4;
        BlockPos column = new BlockPos(x, level.getMinY(), z);
        level.getChunkAt(column);
        TerraformBiomeLogic.changeCell(level, new PlanetBiomeSource(List.of(desert), 123L), x, z);
        helper.assertTrue(
                level.getChunkAt(column)
                        .getNoiseBiome(x >> 2, level.getMinY() >> 2, z >> 2)
                        .is(desert),
                "Terraforming did not rewrite the loaded chunk's biome column");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void terraformedBiomeTargetsSurviveReload(GameTestHelper helper) {
        Planet planet = new Planet(72, "Terraforming test");
        planet.temperature = 286;
        planet.atmosphere = 25;
        TerraformBiomeLogic.changeAtmosphere(planet, 26, 12345L);
        helper.assertTrue(
                !planet.terraformedBiomes.isEmpty(),
                "Crossing the low-pressure boundary did not select terraformed biomes");
        var selected = List.copyOf(planet.terraformedBiomes);
        TerraformBiomeLogic.changeAtmosphere(planet, 27, 12345L);
        helper.assertTrue(
                planet.terraformedBiomes.equals(selected), "Biome targets rerolled inside one atmosphere class");
        Planet reloaded = Planet.load(planet.save());
        helper.assertTrue(
                reloaded.terraformedBiomes.equals(selected),
                "Terraforming biome targets did not survive save and reload");
        TerraformBiomeLogic.changeAtmosphere(reloaded, 25, 12345L);
        helper.assertTrue(
                reloaded.terraformedBiomes.contains(Identifier.fromNamespaceAndPath("adv_rocketry", "moon")),
                "Returning to an airless atmosphere did not restore regolith biomes");
        helper.succeed();
    }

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
                    server.registryAccess().lookupOrThrow(Registries.FEATURE).containsKey(id),
                    "Configurable overworld ore feature did not register: " + ore);
            var placed = server.registryAccess()
                    .lookupOrThrow(Registries.PLACED_FEATURE)
                    .getValue(id);
            helper.assertTrue(
                    placed != null
                            && placed.feature().value() instanceof OreWorldgen.ConfigurableOre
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
                        .destroyOnUse(),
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
                forestLevel,
                RandomSource.create(42),
                saplingPos,
                forestLevel.getBlockState(saplingPos),
                BonemealSource.INTERACTION);
        helper.assertTrue(
                forestLevel.getBlockState(saplingPos).getValue(AlienSaplingBlock.STAGE) == 1,
                "Alien sapling skipped its first growth stage");
        sapling.performBonemeal(
                forestLevel,
                RandomSource.create(42),
                saplingPos,
                forestLevel.getBlockState(saplingPos),
                BonemealSource.INTERACTION);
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

    @GameTest(template = "empty", timeoutTicks = 1200)
    public static void originalMoonLandingSite(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        for (String milestone : new String[] {
            "root",
            "beer",
            "blockpresser",
            "crystalline",
            "dilithium",
            "electrifying",
            "feeltheheat",
            "flightofpheonix",
            "givingitallshesgot",
            "holographic",
            "moonlanding",
            "onesmallstep",
            "rollin",
            "spindoctor",
            "suitedup",
            "warp",
            "wenttothemoon"
        })
            helper.assertTrue(
                    server.getAdvancements().get(Identifier.fromNamespaceAndPath("adv_rocketry", "normal/" + milestone))
                            != null,
                    "Original advancement did not load: " + milestone);
        var moon = PlanetRuntime.create(server, GalaxyData.get(server).planets.get(1));
        moon.getChunk(146, 4);
        BlockPos site = new BlockPos(2347, moon.getHeight(Heightmap.Types.WORLD_SURFACE, 2347, 67) - 4, 67);
        boolean foundMotor = false;
        for (int y = site.getY(); y < site.getY() + 8; y++)
            if (moon.getBlockState(new BlockPos(2347, y, 67))
                    .is(RocketRegistry.PARTS.get("rocket_motor").get())) foundMotor = true;
        helper.assertTrue(foundMotor, "Original Luna lander motor was not generated");
        helper.succeed();
    }
}
