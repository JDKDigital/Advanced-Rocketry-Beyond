package advRocketry.rocket;

import advRocketry.AdvancedRocketryConfig;
import advRocketry.DataMaps;
import advRocketry.orbit.Station;
import advRocketry.processing.ProcessingFluids;
import advRocketry.space.GalaxyData;
import advRocketry.space.Planet;
import advRocketry.testing.GameTest;
import advRocketry.testing.GameTestHolder;
import advRocketry.testing.TestRocketParts;
import advRocketry.util.AssemblyFailure;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.RegistryOps;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.registries.datamaps.DataMapType;

@GameTestHolder("adv_rocketry")
public final class RocketPartTests {
    private static RocketPartBlock shipped(String id) {
        return RocketRegistry.PARTS.get(id).get();
    }

    private static boolean hasEntry(String id, DataMapType<Block, ?> type) {
        return shipped(id).builtInRegistryHolder().getData(type) != null;
    }

    @GameTest(template = "empty")
    public static void shippedPartsKeepTheirStats(GameTestHelper helper) {
        // Tank and guidance defaults equal the shipped values, so check that the shipped entries loaded.
        helper.assertTrue(
                hasEntry("rocket_motor", DataMaps.ROCKET_ENGINE)
                        && hasEntry("advanced_rocket_motor", DataMaps.ROCKET_ENGINE)
                        && hasEntry("nuclear_rocket_motor", DataMaps.ROCKET_ENGINE)
                        && hasEntry("fuel_tank", DataMaps.ROCKET_TANK)
                        && hasEntry("nuclear_fuel_tank", DataMaps.ROCKET_TANK)
                        && hasEntry("guidance_computer", DataMaps.ROCKET_GUIDANCE),
                "A shipped rocket part data map entry did not load");
        var motor = shipped("rocket_motor").engine();
        var advanced = shipped("advanced_rocket_motor").engine();
        var nuclear = shipped("nuclear_rocket_motor").engine();
        helper.assertTrue(
                motor.equals(new RocketPartStats.Engine(RocketPartBlock.Fuel.MONOPROPELLANT, 10, 1))
                        && advanced.equals(new RocketPartStats.Engine(RocketPartBlock.Fuel.MONOPROPELLANT, 50, 3))
                        && nuclear.equals(new RocketPartStats.Engine(RocketPartBlock.Fuel.NUCLEAR, 0, 1)),
                "Shipped engine stats changed");
        helper.assertTrue(
                shipped("fuel_tank").tank().equals(new RocketPartStats.Tank(RocketPartBlock.Fuel.MONOPROPELLANT, 1000))
                        && shipped("nuclear_fuel_tank")
                                .tank()
                                .equals(new RocketPartStats.Tank(RocketPartBlock.Fuel.NUCLEAR, 1000)),
                "Shipped tank stats changed");
        helper.assertTrue(
                shipped("guidance_computer").guidance().equals(RocketPartStats.Guidance.DEFAULT),
                "Guidance computer gained an orbit window");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void misplacedAndMissingStatsAreReported(GameTestHelper helper) {
        var problems =
                RocketPartStats.problems(helper.getLevel().registryAccess().lookupOrThrow(Registries.BLOCK));
        helper.assertTrue(
                problems.stream()
                        .anyMatch(problem -> problem.contains("rocket_guidance entry for rocket_part_test:scrap_tank")),
                "A guidance entry on a tank was not reported: " + problems);
        helper.assertTrue(
                problems.stream()
                                .anyMatch(problem -> problem.contains("rocket_part_test:bare_motor produces no thrust"))
                        && problems.stream()
                                .anyMatch(problem ->
                                        problem.contains("rocket_builder entry for rocket_part_test:scrap_motor")),
                "An engine without an entry was not reported: " + problems);
        helper.assertTrue(
                problems.stream()
                        .noneMatch(problem ->
                                problem.contains(" for adv_rocketry:") || problem.contains("engine adv_rocketry:")),
                "ARB's own parts reported problems: " + problems);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void partsFromOtherModsUseTheComponentEntity(GameTestHelper helper) {
        var level = helper.getLevel();
        var tankBlock = TestRocketParts.block(TestRocketParts.SCRAP_TANK);
        helper.assertTrue(
                RocketRegistry.BLOCK_ENTITY.get().isValid(tankBlock.defaultBlockState())
                        && RocketRegistry.parts().anyMatch(part -> part == tankBlock),
                "Rocket component entity does not accept another mod's tank");
        BlockPos pos = helper.absolutePos(new BlockPos(2, 2, 2));
        level.setBlock(pos, tankBlock.defaultBlockState(), 2);
        if (!(level.getBlockEntity(pos) instanceof RocketBlockEntity component))
            throw new IllegalStateException("Another mod's tank has no rocket component entity");
        int filled = component.tank.fill(
                new FluidStack(
                        ProcessingFluids.DEFINITIONS.get("rocket_fuel").source.get(), 5000),
                IFluidHandler.FluidAction.EXECUTE);
        helper.assertTrue(
                tankBlock.tank().capacity() == 600 && filled == tankBlock.tank().scaledCapacity(),
                "Tank capacity did not follow its data map entry: filled " + filled);
        helper.assertTrue(
                component.tank.fill(new FluidStack(Fluids.WATER, 100), IFluidHandler.FluidAction.SIMULATE) == 0,
                "Tank accepted a fluid that is not a propellant for its fuel");
        var bare = TestRocketParts.block(TestRocketParts.BARE_MOTOR);
        helper.assertTrue(
                bare.engine().equals(RocketPartStats.Engine.NONE),
                "An engine without a data map entry did not fall back to no thrust");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void builderPartsReadBlocksListsAndTags(GameTestHelper helper) {
        var ops = RegistryOps.create(JsonOps.INSTANCE, helper.getLevel().registryAccess());
        var motor = shipped("rocket_motor");
        var tank = shipped("fuel_tank");
        var single = builder(ops, "\"adv_rocketry:rocket_motor\"");
        var list = builder(ops, "[\"adv_rocketry:rocket_motor\", \"adv_rocketry:fuel_tank\"]");
        var tag = builder(ops, "\"#rocket_part_test:scrap_builder_parts\"");
        helper.assertTrue(single.accepts(motor) && !single.accepts(tank), "A single block was not read");
        helper.assertTrue(list.accepts(motor) && list.accepts(tank), "A list of blocks was not read");
        helper.assertTrue(
                tag.accepts(TestRocketParts.block(TestRocketParts.SCRAP_MOTOR)) && !tag.accepts(motor),
                "A block tag was not read");
        for (var builder : List.of(single, list, tag)) {
            var json = RocketPartStats.Builder.CODEC.encodeStart(ops, builder).getOrThrow();
            helper.assertTrue(
                    RocketPartStats.Builder.CODEC.parse(ops, json).getOrThrow().equals(builder),
                    "Builder parts changed when saved: " + json);
        }
        helper.assertTrue(
                RocketPartStats.Builder.CODEC
                        .parse(ops, JsonParser.parseString("{\"parts\": \"rocket_part_test:missing\"}"))
                        .isError(),
                "An unknown block was accepted");
        helper.succeed();
    }

    private static RocketPartStats.Builder builder(RegistryOps<JsonElement> ops, String parts) {
        return RocketPartStats.Builder.CODEC
                .parse(ops, JsonParser.parseString("{\"parts\": " + parts + "}"))
                .getOrThrow();
    }

    private static RocketStructure capture(GameTestHelper helper, BlockPos origin) {
        return capture(
                helper, origin, RocketRegistry.PARTS.get("rocket_builder").get());
    }

    private static RocketStructure capture(GameTestHelper helper, BlockPos origin, RocketPartBlock builderBlock) {
        var builder = new RocketBlockEntity(BlockPos.ZERO, builderBlock.defaultBlockState());
        var ship = new RocketStructure();
        ship.width = 2;
        ship.depth = 1;
        ship.height = 3;
        boolean guidance = RocketAssembly.capture(
                builder,
                helper.getLevel(),
                ship,
                origin,
                Direction.DOWN,
                Component.literal("rocket"),
                Component.literal("engines face down"));
        helper.assertTrue(guidance, "Another mod's guidance part was not recognised");
        return ship;
    }

    @GameTest(template = "empty")
    public static void limitedBuilderOnlyAssemblesItsParts(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos origin = helper.absolutePos(new BlockPos(2, 2, 2));
        var limited = TestRocketParts.block(TestRocketParts.LIMITED_BUILDER);
        var rocketMotor = RocketRegistry.PARTS.get("rocket_motor").get();
        level.setBlock(
                origin, TestRocketParts.block(TestRocketParts.SCRAP_MOTOR).defaultBlockState(), 2);
        level.setBlock(origin.east(), Blocks.IRON_BLOCK.defaultBlockState(), 2);
        level.setBlock(
                origin.above(),
                TestRocketParts.block(TestRocketParts.SCRAP_TANK).defaultBlockState(),
                2);
        level.setBlock(
                origin.above(2),
                TestRocketParts.block(TestRocketParts.MOON_GUIDANCE).defaultBlockState(),
                2);
        helper.assertTrue(limited.builder().parts().isPresent(), "The limited builder has no parts list");
        capture(helper, origin, limited);
        level.setBlock(origin.east(), rocketMotor.defaultBlockState(), 2);
        AssemblyFailure refusal = null;
        try {
            capture(helper, origin, limited);
        } catch (AssemblyFailure failure) {
            refusal = failure;
        }
        helper.assertTrue(
                refusal != null
                        && refusal.component().getContents() instanceof TranslatableContents message
                        && message.getKey().equals("message.adv_rocketry.rocket_assembly.this_builder_cannot_assemble")
                        && message.getArgs().length == 1
                        && message.getArgs()[0] instanceof Component part
                        && part.getContents() instanceof TranslatableContents name
                        && name.getKey().equals(rocketMotor.getDescriptionId()),
                "The limited builder did not refuse ARB's Rocket Motor by name");
        capture(helper, origin);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void assemblySumsDataMapStatsAndCombinesGuidanceWindows(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos origin = helper.absolutePos(new BlockPos(2, 2, 2));
        var scrapTank = TestRocketParts.block(TestRocketParts.SCRAP_TANK);
        var fuelTank = RocketRegistry.PARTS.get("fuel_tank").get();
        level.setBlock(
                origin, TestRocketParts.block(TestRocketParts.SCRAP_MOTOR).defaultBlockState(), 2);
        level.setBlock(
                origin.east(), RocketRegistry.PARTS.get("rocket_motor").get().defaultBlockState(), 2);
        level.setBlock(origin.above(), scrapTank.defaultBlockState(), 2);
        level.setBlock(origin.above().east(), fuelTank.defaultBlockState(), 2);
        level.setBlock(
                origin.above(2),
                TestRocketParts.block(TestRocketParts.MOON_GUIDANCE).defaultBlockState(),
                2);
        var ship = capture(helper, origin);
        helper.assertTrue(
                ship.thrust == Math.round(16 * AdvancedRocketryConfig.rocketThrustMultiplier())
                        && ship.consumption == 4
                        && ship.fuel == RocketPartBlock.Fuel.MONOPROPELLANT,
                "Engine stats were not summed from the data map: thrust " + ship.thrust + ", consumption "
                        + ship.consumption);
        helper.assertTrue(
                ship.capacity
                        == scrapTank.tank().scaledCapacity() + fuelTank.tank().scaledCapacity(),
                "Tank capacity was not summed per tank: " + ship.capacity);
        var moonOnly = new RocketPartStats.Guidance(Optional.empty(), Optional.of(0));
        helper.assertTrue(
                ship.guidance.equals(moonOnly)
                        && RocketStructure.load(ship.save(false)).guidance.equals(moonOnly),
                "Guidance window was not recorded or saved");
        level.setBlock(
                origin.above(2).east(),
                TestRocketParts.block(TestRocketParts.INNER_GUIDANCE).defaultBlockState(),
                2);
        helper.assertTrue(
                capture(helper, origin)
                        .guidance
                        .equals(new RocketPartStats.Guidance(Optional.empty(), Optional.of(600))),
                "A second guidance part did not widen the window");
        level.setBlock(
                origin.above(2).east(),
                RocketRegistry.PARTS.get("guidance_computer").get().defaultBlockState(),
                2);
        var unlimited = capture(helper, origin);
        helper.assertTrue(
                unlimited.guidance.equals(RocketPartStats.Guidance.DEFAULT)
                        && RocketStructure.load(unlimited.save(false))
                                .guidance
                                .equals(RocketPartStats.Guidance.DEFAULT),
                "A guidance computer without a window did not remove the limit");
        helper.succeed();
    }

    private static Planet planet(GalaxyData galaxy, String location) {
        return galaxy.planets.values().stream()
                .filter(planet -> Identifier.parse(location).equals(planet.location))
                .findFirst()
                .orElseThrow();
    }

    @GameTest(template = "empty")
    public static void guidanceWindowLimitsDestinations(GameTestHelper helper) {
        var level = helper.getLevel();
        var galaxy = GalaxyData.get(level.getServer());
        Planet earth = galaxy.planets.get(GalaxyData.EARTH_ID);
        Planet luna = planet(galaxy, "adv_rocketry:luna");
        Planet rime = planet(galaxy, "adv_rocketry:rime");
        Planet tholin = planet(galaxy, "adv_rocketry:tholin");
        var moon = TestRocketParts.block(TestRocketParts.MOON_GUIDANCE).guidance();
        var inner = TestRocketParts.block(TestRocketParts.INNER_GUIDANCE).guidance();
        var outer = TestRocketParts.block(TestRocketParts.OUTER_GUIDANCE).guidance();
        var unlimited = RocketPartStats.Guidance.DEFAULT;
        helper.assertTrue(
                moon.allows(earth, luna, galaxy.planets::get)
                        && moon.allows(luna, earth, galaxy.planets::get)
                        && !moon.allows(earth, rime, galaxy.planets::get),
                "max_orbit 0 did not stop at the moon system");
        helper.assertTrue(
                inner.allows(earth, rime, galaxy.planets::get)
                        && inner.allows(luna, rime, galaxy.planets::get)
                        && !inner.allows(earth, tholin, galaxy.planets::get),
                "max_orbit 600 did not cover Rime (525) and stop before Tholin (760)");
        helper.assertTrue(
                !inner.allows(rime, tholin, galaxy.planets::get), "Reaching Rime extended the window to Tholin");
        helper.assertTrue(
                outer.allows(earth, tholin, galaxy.planets::get)
                        && !outer.allows(earth, rime, galaxy.planets::get)
                        && outer.allows(earth, luna, galaxy.planets::get),
                "min_orbit 600 did not skip Rime, reach Tholin and keep the home moon system");
        helper.assertTrue(unlimited.allows(earth, tholin, galaxy.planets::get), "No window still limited travel");
        helper.assertTrue(
                moon.widest(inner).equals(inner) && inner.widest(outer).equals(unlimited),
                "Combined guidance windows are wrong");
        helper.assertTrue(
                RocketPartStats.Guidance.CODEC
                        .parse(JsonOps.INSTANCE, JsonParser.parseString("{\"min_orbit\": 300, \"max_orbit\": 200}"))
                        .isError(),
                "A window with min_orbit above max_orbit was accepted");
        BlockPos pos = helper.absolutePos(new BlockPos(2, 2, 2));
        var moonSystem = GuidanceComputer.destinations(level, pos, moon);
        helper.assertTrue(
                moonSystem.contains(luna) && !moonSystem.contains(rime), "max_orbit 0 listed the wrong bodies");
        var near = GuidanceComputer.destinations(level, pos, inner);
        helper.assertTrue(near.contains(rime) && !near.contains(tholin), "max_orbit 600 listed the wrong bodies");
        helper.assertTrue(
                GuidanceComputer.destinations(level, pos, unlimited).contains(tholin),
                "Unlimited guidance lost a planet");
        level.setBlock(pos, TestRocketParts.block(TestRocketParts.MOON_GUIDANCE).defaultBlockState(), 2);
        if (!(level.getBlockEntity(pos) instanceof RocketBlockEntity computer))
            throw new IllegalStateException("Moon guidance part has no rocket component entity");
        computer.destination = rime.id;
        computer.cycleDestination();
        helper.assertTrue(
                computer.destination == earth.id || computer.destination == luna.id,
                "Guidance part cycled outside its own window");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void moonOnlyGuidanceLaunchesWithinTheMoonSystem(GameTestHelper helper) {
        var level = helper.getLevel();
        var structure = new RocketStructure();
        structure.capacity = 10000;
        structure.thrust = 1000;
        structure.consumption = 1;
        structure.destination = planet(GalaxyData.get(level.getServer()), "adv_rocketry:luna").id;
        structure.guidance = new RocketPartStats.Guidance(Optional.empty(), Optional.of(0));
        var rocket = RocketRegistry.ROCKET.get().create(level, EntitySpawnReason.COMMAND);
        helper.assertTrue(rocket != null, "Rocket entity is missing");
        rocket.initialize(structure, helper.absolutePos(new BlockPos(5, 4, 5)));
        rocket.fluids.fill(
                new FluidStack(
                        ProcessingFluids.DEFINITIONS.get("rocket_fuel").source.get(), 10000),
                IFluidHandler.FluidAction.EXECUTE);
        level.addFreshEntity(rocket);
        helper.assertTrue(
                rocket.launchFromMonitor() && rocket.flight() == 1,
                "Moon-only guidance could not launch toward the moon");
        rocket.discard();
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void guidanceSetWithAStationChipSurvivesAssembly(GameTestHelper helper) {
        var level = helper.getLevel();
        var galaxy = GalaxyData.get(level.getServer());
        var station = new Station();
        station.deployed = true;
        station.orbitPlanet = galaxy.planet(level).id;
        long id = galaxy.newStation(station);
        BlockPos origin = helper.absolutePos(new BlockPos(2, 2, 2));
        level.setBlock(
                origin, TestRocketParts.block(TestRocketParts.SCRAP_MOTOR).defaultBlockState(), 2);
        level.setBlock(
                origin.above(),
                TestRocketParts.block(TestRocketParts.SCRAP_TANK).defaultBlockState(),
                2);
        level.setBlock(
                origin.above(2),
                RocketRegistry.PARTS.get("guidance_computer").get().defaultBlockState(),
                2);
        var computer = (RocketBlockEntity) level.getBlockEntity(origin.above(2));
        computer.destination = GalaxyData.SPACE_ID;
        computer.stationId = id;
        var ship = capture(helper, origin);
        galaxy.stations.remove(id);
        galaxy.setDirty();
        helper.assertTrue(
                ship.destination == GalaxyData.SPACE_ID && ship.stationId == id,
                "Assembly replaced the station with planet " + ship.destination);
        helper.succeed();
    }
}
