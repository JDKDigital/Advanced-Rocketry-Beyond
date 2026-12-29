package advRocketry.orbit;

import advRocketry.AdvancedRocketryConfig;
import advRocketry.ModComponents;
import advRocketry.TestMultiblocks;
import advRocketry.processing.MachinePorts;
import advRocketry.processing.PortBlockEntity;
import advRocketry.processing.ProcessingFluids;
import advRocketry.processing.ProcessingRegistry;
import advRocketry.rocket.RocketBlockEntity;
import advRocketry.rocket.RocketEntity;
import advRocketry.rocket.RocketRegistry;
import advRocketry.rocket.RocketStructure;
import advRocketry.rocket.TransferSaves;
import advRocketry.space.GalaxyData;
import advRocketry.space.Planet;
import advRocketry.space.PlanetRuntime;
import advRocketry.testing.EntityTags;
import advRocketry.testing.GameTest;
import advRocketry.testing.GameTestHolder;
import advRocketry.util.IdOrTag;
import java.io.IOException;
import java.lang.reflect.Field;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

@GameTestHolder("adv_rocketry")
public final class StationTests {
    @GameTest(template = "empty")
    public static void warpDestinationsCanLeaveOutTheStationsOwnStarSystem(GameTestHelper helper) {
        var galaxy = GalaxyData.get(helper.getLevel().getServer());
        var earth = galaxy.planets.get(GalaxyData.EARTH_ID);
        var station = new Station();
        station.orbitPlanet = earth.id;
        var everywhere = WarpLogic.destinations(galaxy.planets.values(), station, true);
        var otherStars = WarpLogic.destinations(galaxy.planets.values(), station, false);
        helper.assertTrue(
                AdvancedRocketryConfig.warpWithinStarSystem(), "Warps within a star system are off by default");
        helper.assertTrue(
                everywhere.stream().anyMatch(planet -> planet.star == earth.star && planet.id != earth.id),
                "Warps did not list planets around the station's own star");
        helper.assertTrue(
                otherStars.stream().noneMatch(planet -> planet.star == earth.star)
                        && otherStars.stream().anyMatch(planet -> planet.star != earth.star),
                "Limiting warps to other star systems listed the wrong planets");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void stationChipLinksAStationOverAnotherPlanetOnlyWithTravelOn(GameTestHelper helper) {
        var level = helper.getLevel();
        var galaxy = GalaxyData.get(level.getServer());
        var rime = galaxy.planets.values().stream()
                .filter(planet -> Identifier.parse("adv_rocketry:rime").equals(planet.location))
                .findFirst()
                .orElseThrow();
        var station = new Station();
        station.deployed = true;
        station.orbitPlanet = rime.id;
        long id = galaxy.newStation(station);
        try {
            BlockPos pos = helper.absolutePos(new BlockPos(2, 2, 2));
            level.setBlock(
                    pos, RocketRegistry.PARTS.get("guidance_computer").get().defaultBlockState(), 2);
            if (!(level.getBlockEntity(pos) instanceof RocketBlockEntity guidance))
                throw new IllegalStateException("Guidance computer has no rocket component entity");
            helper.assertTrue(
                    !StationChipItem.linkGuidance(level, guidance, id, null, false) && guidance.stationId != id,
                    "A chip linked a station over another planet with travel within the star system off");
            helper.assertTrue(
                    StationChipItem.linkGuidance(level, guidance, id, null, true)
                            && guidance.stationId == id
                            && guidance.destination == GalaxyData.SPACE_ID,
                    "A chip could not link a station over another planet with travel within the star system on");
        } finally {
            galaxy.stations.remove(id);
            galaxy.setDirty();
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void holographicSelectorTargetsStationWarpAndHonorsRedstone(GameTestHelper helper) {
        GalaxyData galaxy = GalaxyData.get(helper.getLevel().getServer());
        var space = PlanetRuntime.create(helper.getLevel().getServer(), galaxy.planets.get(GalaxyData.SPACE_ID));
        Station station = new Station();
        station.deployed = true;
        station.orbitPlanet = GalaxyData.EARTH_ID;
        long stationId = galaxy.newStation(station);
        int coordinate = 800000 + (int) stationId * 256;
        station.x = coordinate;
        station.y = 120;
        station.z = coordinate;
        BlockPos pos = new BlockPos(coordinate, 120, coordinate);
        space.setBlock(pos, OrbitalRegistry.HOLOGRAPHIC_SELECTOR.get().defaultBlockState(), 2);
        OrbitalBlockEntity selector = (OrbitalBlockEntity) space.getBlockEntity(pos);
        HolographicSelectorLogic.control(selector, 41);
        helper.assertTrue(selector.hologram.target >= 0, "Hologram found no planet in Sol");
        HolographicSelectorLogic.control(selector, 43);
        HolographicSelectorLogic.control(selector, 41);
        HolographicSelectorLogic.control(selector, 41);
        helper.assertTrue(selector.hologram.target == 1, "Hologram did not navigate from Earth to Luna");
        HolographicSelectorLogic.control(selector, 42);
        helper.assertTrue(station.warpTarget == 1, "Hologram did not set the station's warp target");
        space.setBlock(pos.east(), OrbitalRegistry.WARP_CONTROLLER.get().defaultBlockState(), 2);
        BlockPos corePos = pos.east(4);
        buildWarpCore(space, corePos);
        OrbitalBlockEntity controller = (OrbitalBlockEntity) space.getBlockEntity(pos.east());
        PortBlockEntity input = WarpCoreLogic.input((OrbitalBlockEntity) space.getBlockEntity(corePos));
        controller.energy.receiveEnergy(1000, false);
        input.inventory.setStackInSlot(
                0,
                new ItemStack(
                        ProcessingRegistry.PART_ITEMS.get("dilithium_crystal").get()));
        ((OrbitalBlockEntity) space.getBlockEntity(corePos)).tick();
        controller.warpDestination = GalaxyData.EARTH_ID;
        helper.assertTrue(
                WarpLogic.warp(controller), "Warp controller ignored holographic target: " + controller.status);
        helper.assertTrue(
                galaxy.stations.get(stationId).warpDestination == 1, "Station warped to the controller's stale target");
        HolographicSelectorLogic.control(selector, 48);
        helper.assertTrue(
                !HolographicSelectorLogic.enabled(selector), "Signal-controlled hologram stayed active without power");
        space.setBlock(pos.west(), Blocks.REDSTONE_BLOCK.defaultBlockState(), 2);
        helper.assertTrue(
                HolographicSelectorLogic.enabled(selector), "Signal-controlled hologram did not light when powered");
        BlockPos panelPos = pos.south(2);
        space.setBlock(panelPos, OrbitalRegistry.HOLOGRAPHIC_SELECTOR.get().defaultBlockState(), 2);
        OrbitalBlockEntity panel = (OrbitalBlockEntity) space.getBlockEntity(panelPos);
        helper.assertTrue(
                panel.selectorControls() && panel.holographicSelector(),
                "Holographic selector did not retain station controls");
        HolographicSelectorLogic.control(panel, 41);
        helper.assertTrue(panel.hologram.target >= 0, "Planet selector could not navigate the star system");
        panel.hologram.target = 0;
        HolographicSelectorLogic.control(panel, 42);
        helper.assertTrue(
                galaxy.stations.get(stationId).warpTarget == 0, "Planet selector did not set the station warp target");
        galaxy.stations.remove(stationId);
        galaxy.setDirty();
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void orientationControllerStoresRotationAndHonorsAnchor(GameTestHelper helper) {
        GalaxyData galaxy = GalaxyData.get(helper.getLevel().getServer());
        var space = PlanetRuntime.create(helper.getLevel().getServer(), galaxy.planets.get(GalaxyData.SPACE_ID));
        Station station = new Station();
        station.deployed = true;
        station.orbitPlanet = GalaxyData.EARTH_ID;
        long stationId = galaxy.newStation(station);
        int coordinate = 600000 + (int) stationId * 256;
        station.x = coordinate;
        station.z = coordinate;
        BlockPos pos = new BlockPos(coordinate, 120, coordinate);
        space.setBlock(pos, OrbitalRegistry.STATION_ORIENTATION_CONTROLLER.get().defaultBlockState(), 2);
        OrbitalBlockEntity controller = (OrbitalBlockEntity) space.getBlockEntity(pos);
        StationMotionLogic.adjustRotation(controller, 1, 10);
        StationMotionLogic.tickOrientation(controller);
        double angle = galaxy.stations.get(stationId).rotationAngle[1];
        helper.assertTrue(
                Math.abs(angle - .05) < .000001 && StationMotionLogic.targetRotation(controller, 1) == 10,
                "Station rotation target did not advance its angle");
        galaxy.stations.get(stationId).anchored = true;
        StationMotionLogic.tickOrientation(controller);
        helper.assertTrue(galaxy.stations.get(stationId).rotationAngle[1] == angle, "Anchored station kept rotating");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void altitudeControllerMovesPersistentStation(GameTestHelper helper) {
        GalaxyData galaxy = GalaxyData.get(helper.getLevel().getServer());
        var space = PlanetRuntime.create(helper.getLevel().getServer(), galaxy.planets.get(GalaxyData.SPACE_ID));
        Station station = new Station();
        station.deployed = true;
        station.orbitPlanet = GalaxyData.EARTH_ID;
        long stationId = galaxy.newStation(station);
        int coordinate = 500000 + (int) stationId * 256;
        station.x = coordinate;
        station.z = coordinate;
        BlockPos pos = new BlockPos(coordinate, 120, coordinate);
        space.setBlock(pos, OrbitalRegistry.STATION_ALTITUDE_CONTROLLER.get().defaultBlockState(), 2);
        OrbitalBlockEntity controller = (OrbitalBlockEntity) space.getBlockEntity(pos);
        StationMotionLogic.adjustAltitude(controller, 10);
        helper.assertTrue(
                StationMotionLogic.targetAltitude(controller) == 14, "Station target altitude did not change");
        for (int tick = 0; tick < 20; tick++) StationMotionLogic.tickAltitude(controller);
        helper.assertTrue(
                galaxy.stations.get(stationId).altitude > 4, "Station altitude did not advance toward its target");
        float anchoredAltitude = galaxy.stations.get(stationId).altitude;
        galaxy.stations.get(stationId).anchored = true;
        StationMotionLogic.tickAltitude(controller);
        helper.assertTrue(
                galaxy.stations.get(stationId).altitude == anchoredAltitude, "Anchored station changed altitude");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void verticalDockingPortsAttachModule(GameTestHelper helper) {
        GalaxyData galaxy = GalaxyData.get(helper.getLevel().getServer());
        var space = PlanetRuntime.create(helper.getLevel().getServer(), galaxy.planets.get(GalaxyData.SPACE_ID));
        Station station = new Station();
        station.deployed = true;
        station.orbitPlanet = GalaxyData.EARTH_ID;
        long stationId = galaxy.newStation(station);
        BlockPos destination = new BlockPos(300000 + (int) stationId * 256, 130, 300256);
        station.x = destination.getX();
        station.z = destination.getZ();
        space.setBlock(
                destination,
                OrbitalRegistry.DOCKING_PORT
                        .get()
                        .defaultBlockState()
                        .setValue(DockingPortBlock.FACING, Direction.DOWN),
                2);
        OrbitalBlockEntity port = (OrbitalBlockEntity) space.getBlockEntity(destination);
        String label = "vertical_" + stationId;
        helper.assertTrue(DockingPortLogic.configure(port, label, ""), "Vertical station port could not be labeled");
        RocketStructure module = new RocketStructure();
        CompoundTag portData = new CompoundTag();
        portData.putString("docking_target", label);
        module.cells.add(new RocketStructure.Cell(
                BlockPos.ZERO,
                OrbitalRegistry.DOCKING_PORT.get().defaultBlockState().setValue(DockingPortBlock.FACING, Direction.UP),
                portData));
        module.cells.add(
                new RocketStructure.Cell(new BlockPos(0, -1, 0), Blocks.STONE.defaultBlockState(), new CompoundTag()));
        helper.assertTrue(
                DockingPortLogic.attach(space, galaxy, module, 0) == stationId,
                "Vertical docking did not match opposite up/down faces");
        helper.assertTrue(
                space.getBlockState(destination.below()).is(OrbitalRegistry.DOCKING_PORT.get())
                        && space.getBlockState(destination.below(2)).is(Blocks.STONE),
                "Vertical module was not placed below the station port");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void matchingDockingPortsAttachRotatedModule(GameTestHelper helper) {
        var level = helper.getLevel();
        var galaxy = GalaxyData.get(level.getServer());
        var space = PlanetRuntime.create(level.getServer(), galaxy.planets.get(GalaxyData.SPACE_ID));
        Station station = new Station();
        station.deployed = true;
        station.orbitPlanet = GalaxyData.EARTH_ID;
        long stationId = galaxy.newStation(station);
        BlockPos destination = new BlockPos(300000 + (int) stationId * 256, 120, 300000);
        station.x = destination.getX();
        station.z = destination.getZ();
        space.setBlock(
                destination,
                OrbitalRegistry.DOCKING_PORT
                        .get()
                        .defaultBlockState()
                        .setValue(DockingPortBlock.FACING, Direction.EAST),
                2);
        OrbitalBlockEntity port = (OrbitalBlockEntity) space.getBlockEntity(destination);
        String label = "cargo_" + stationId;
        helper.assertTrue(DockingPortLogic.configure(port, label, ""), "Station port could not be labeled");
        RocketStructure module = new RocketStructure();
        CompoundTag portData = new CompoundTag();
        portData.putString("docking_id", "module");
        portData.putString("docking_target", label);
        module.cells.add(new RocketStructure.Cell(
                new BlockPos(1, 0, 0),
                OrbitalRegistry.DOCKING_PORT
                        .get()
                        .defaultBlockState()
                        .setValue(DockingPortBlock.FACING, Direction.EAST),
                portData));
        module.cells.add(new RocketStructure.Cell(BlockPos.ZERO, Blocks.STONE.defaultBlockState(), new CompoundTag()));
        Station packedRecord = new Station();
        packedRecord.deployed = false;
        packedRecord.structure = module.save(true);
        long moduleId = galaxy.newStation(packedRecord);
        ItemStack packed = new ItemStack(OrbitalRegistry.STATION.get());
        packed.set(ModComponents.STATION_LINK, new StationLink(moduleId));
        BlockPos hatchPos = helper.absolutePos(new BlockPos(4, 3, 4));
        level.setBlock(hatchPos, OrbitalRegistry.HATCH.get().defaultBlockState(), 2);
        OrbitalBlockEntity hatch = (OrbitalBlockEntity) level.getBlockEntity(hatchPos);
        hatch.inventory.setStackInSlot(0, packed);
        RocketStructure rocket = new RocketStructure();
        rocket.cells.add(new RocketStructure.Cell(
                BlockPos.ZERO,
                OrbitalRegistry.HATCH.get().defaultBlockState(),
                hatch.saveWithFullMetadata(level.registryAccess())));
        helper.assertTrue(
                StationLogic.deployCargo(level, rocket, hatchPos) == 1,
                "Module did not attach to matching station port");
        helper.assertTrue(
                galaxy.stations.get(moduleId).attachedTo == stationId
                        && space.getBlockState(destination.east()).is(OrbitalRegistry.DOCKING_PORT.get())
                        && space.getBlockState(destination.east(2)).is(Blocks.STONE)
                        && space.getBlockState(destination).is(OrbitalRegistry.DOCKING_PORT.get()),
                "Rotated module mismatch: attached="
                        + galaxy.stations.get(moduleId).attachedTo
                        + " expected="
                        + stationId
                        + " first="
                        + space.getBlockState(destination.east())
                        + " second="
                        + space.getBlockState(destination.east(2)));
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 1200)
    public static void warpConsumesDilithiumAndChangesOrbit(GameTestHelper helper) {
        var level = helper.getLevel();
        var galaxy = GalaxyData.get(level.getServer());
        int stationCoordinate = 200000 + (galaxy.stations.size() + 1) * 256;
        Station station = new Station();
        station.deployed = true;
        station.orbitPlanet = GalaxyData.EARTH_ID;
        station.x = stationCoordinate;
        station.y = 120;
        station.z = stationCoordinate;
        long id = galaxy.newStation(station);
        var space = PlanetRuntime.create(level.getServer(), galaxy.planets.get(GalaxyData.SPACE_ID));
        BlockPos corePos = new BlockPos(stationCoordinate, 120, stationCoordinate);
        BlockPos controlPos = corePos.north(40);
        buildWarpCore(space, corePos);
        space.setBlock(controlPos, OrbitalRegistry.WARP_CONTROLLER.get().defaultBlockState(), 2);
        OrbitalBlockEntity core = (OrbitalBlockEntity) space.getBlockEntity(corePos);
        OrbitalBlockEntity controller = (OrbitalBlockEntity) space.getBlockEntity(controlPos);
        PortBlockEntity input = WarpCoreLogic.input(core);
        input.inventory.setStackInSlot(
                0,
                new ItemStack(
                        ProcessingRegistry.PART_ITEMS.get("dilithium_crystal").get(), 2));
        core.tick();
        controller.energy.receiveEnergy(1000, false);
        controller.warpDestination = 1;
        helper.assertTrue(
                WarpLogic.cost(galaxy.planets.get(GalaxyData.EARTH_ID), galaxy.planets.get(1)) == 1,
                "Parent-moon warp cost differs from original rules");
        var target = galaxy.planets.get(1);
        IdOrTag requirement = new IdOrTag("minecraft:diamond", 2);
        IdOrTag batteryRequirement = IdOrTag.of("adv_rocketry:advanced_battery");
        target.artifacts.add(requirement);
        target.artifacts.add(batteryRequirement);
        try {
            helper.assertTrue(!WarpLogic.warp(controller), "Warp ignored the destination's required artifact");
            controller.inventory.setStackInSlot(4, new ItemStack(Items.DIAMOND, 2));
            controller.inventory.setStackInSlot(
                    5,
                    new ItemStack(ProcessingRegistry.PART_ITEMS.get("battery").get()));
            helper.assertTrue(
                    !WarpLogic.warp(controller), "Warp accepted a basic battery for an advanced battery artifact");
            controller.inventory.setStackInSlot(
                    5,
                    new ItemStack(ProcessingRegistry.PART_ITEMS
                            .get("advanced_battery")
                            .get()));
            helper.assertTrue(WarpLogic.warp(controller), "Warp did not start: " + controller.status);
            helper.assertTrue(galaxy.stations.get(id).orbitPlanet == -1, "Station did not enter warp transit");
            helper.assertTrue(
                    input.inventory.getStackInSlot(0).getCount() == 0
                            && galaxy.stations.get(id).fuel == AdvancedRocketryConfig.fuelPointsPerDilithium() * 2 - 1
                            && controller.energy.getEnergyStored() == 0,
                    "Warp fuel or controller energy was not charged");
            helper.assertTrue(!WarpLogic.warp(controller), "Station warped to its current planet");
            WarpLogic.complete(galaxy, galaxy.stations.get(id).warpEta);
            helper.assertTrue(galaxy.stations.get(id).orbitPlanet == 1, "Station did not reach Luna orbit");
            helper.succeed();
        } finally {
            target.artifacts.remove(requirement);
            target.artifacts.remove(batteryRequirement);
        }
    }

    @GameTest(template = "empty", timeoutTicks = 1200)
    public static void warpReachesGasGiantOrbit(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        var galaxy = GalaxyData.get(server);
        Planet earth = galaxy.planets.get(GalaxyData.EARTH_ID);
        Planet giant = galaxy.planets.values().stream()
                .filter(planet -> planet.gasGiant)
                .findFirst()
                .orElseThrow();
        Station station = new Station();
        station.deployed = true;
        station.orbitPlanet = GalaxyData.EARTH_ID;
        station.fuel = WarpLogic.cost(earth, giant, galaxy, server.overworld().getGameTime());
        long id = galaxy.newStation(station);
        int coordinate = 700000 + (int) id * 256;
        station.x = coordinate;
        station.y = 120;
        station.z = coordinate;
        var space = PlanetRuntime.create(server, galaxy.planets.get(GalaxyData.SPACE_ID));
        BlockPos corePos = new BlockPos(coordinate, 120, coordinate);
        BlockPos controlPos = corePos.north(40);
        BlockPos selectorPos = corePos.north(44);
        buildWarpCore(space, corePos);
        space.setBlock(controlPos, OrbitalRegistry.WARP_CONTROLLER.get().defaultBlockState(), 2);
        space.setBlock(selectorPos, OrbitalRegistry.HOLOGRAPHIC_SELECTOR.get().defaultBlockState(), 2);
        OrbitalBlockEntity core = (OrbitalBlockEntity) space.getBlockEntity(corePos);
        OrbitalBlockEntity controller = (OrbitalBlockEntity) space.getBlockEntity(controlPos);
        OrbitalBlockEntity selector = (OrbitalBlockEntity) space.getBlockEntity(selectorPos);
        core.tick();
        controller.energy.receiveEnergy(1000, false);
        try {
            helper.assertTrue(
                    WarpLogic.destinations(galaxy.planets.values(), station).contains(giant),
                    "Warp Controller did not list the gas giant");
            selector.hologram.target = giant.id;
            HolographicSelectorLogic.control(selector, OrbitalAction.SELECTOR_TARGET.id());
            helper.assertTrue(
                    station.warpTarget != null && station.warpTarget == giant.id,
                    "Holographic selector refused the gas giant: " + selector.status);
            station.warpTarget = null;
            WarpLogic.selectDestination(controller, giant.id);
            helper.assertTrue(
                    controller.warpDestination == giant.id, "Warp Controller refused the gas giant as a destination");
            helper.assertTrue(WarpLogic.warp(controller), "Warp to a gas giant did not start: " + controller.status);
            WarpLogic.complete(galaxy, station.warpEta);
            helper.assertTrue(station.orbitPlanet == giant.id, "Station did not reach gas giant orbit");
            helper.succeed();
        } finally {
            galaxy.stations.remove(id);
        }
    }

    @GameTest(template = "empty", timeoutTicks = 1200)
    public static void rocketCanLandAtDeployedStation(GameTestHelper helper) {
        var level = helper.getLevel();
        var galaxy = GalaxyData.get(level.getServer());
        Station station = new Station();
        station.deployed = true;
        station.orbitPlanet = GalaxyData.EARTH_ID;
        station.x = 1024;
        station.y = 120;
        station.z = 1024;
        long stationId = galaxy.newStation(station);
        var space = PlanetRuntime.create(level.getServer(), galaxy.planets.get(GalaxyData.SPACE_ID));
        space.setBlock(new BlockPos(1024, 120, 1024), Blocks.IRON_BLOCK.defaultBlockState(), 2);
        RocketStructure module = new RocketStructure();
        module.height = 40;
        station.structure = module.save(true);
        RocketStructure structure = new RocketStructure();
        structure.cells.add(new RocketStructure.Cell(
                BlockPos.ZERO, RocketRegistry.PARTS.get("rocket_motor").get().defaultBlockState(), new CompoundTag()));
        structure.thrust = 1000;
        structure.consumption = 1;
        structure.capacity = 10000;
        structure.destination = GalaxyData.SPACE_ID;
        structure.stationId = stationId;
        RocketEntity rocket = RocketRegistry.ROCKET.get().create(level, EntitySpawnReason.COMMAND);
        rocket.initialize(structure, helper.absolutePos(new BlockPos(8, 990, 8)));
        rocket.fluids.fill(
                new FluidStack(
                        ProcessingFluids.DEFINITIONS.get("rocket_fuel").source.get(), 10000),
                IFluidHandler.FluidAction.EXECUTE);
        CompoundTag saved = EntityTags.saveWithoutId(rocket, rocket.level().registryAccess());
        saved.putInt("flight", 1);
        saved.putDouble("vertical_speed", 5);
        EntityTags.load(rocket, rocket.level().registryAccess(), saved);
        level.addFreshEntity(rocket);
        var uuid = rocket.getUUID();
        helper.succeedWhen(() -> {
            var landed = space.getEntity(uuid);
            helper.assertTrue(landed instanceof RocketEntity, "Rocket has not reached space station");
            RocketEntity ship = (RocketEntity) landed;
            helper.assertTrue(
                    ship.flight() == 0,
                    "Rocket has not landed at station: y=" + ship.getY() + ", flight=" + ship.flight());
            helper.assertTrue(ship.getY() == 121, "Rocket stopped above the station floor at y=" + ship.getY());
            helper.assertTrue(
                    ship.structure().destination == GalaxyData.EARTH_ID,
                    "Station flight did not preserve Earth as return destination");
            helper.assertTrue(Math.abs(ship.getX() - 1024) < 32, "Rocket landed away from its destination station");
            ship.discard();
        });
    }

    private static void buildWarpCore(Level level, BlockPos controller) {
        TestMultiblocks.build(level, "warp_core", controller, Direction.NORTH);
    }

    @GameTest(template = "empty")
    public static void warpCoreRequiresFrameAndCapsStationFuel(GameTestHelper helper) {
        var galaxy = GalaxyData.get(helper.getLevel().getServer());
        var space = PlanetRuntime.create(helper.getLevel().getServer(), galaxy.planets.get(GalaxyData.SPACE_ID));
        int coordinate = 900000 + (galaxy.stations.size() + 1) * 256;
        BlockPos corePos = new BlockPos(coordinate, 120, coordinate);
        Station station = new Station();
        station.deployed = true;
        station.orbitPlanet = GalaxyData.EARTH_ID;
        station.x = coordinate;
        station.z = coordinate;
        long stationId = galaxy.newStation(station);
        buildWarpCore(space, corePos);
        OrbitalBlockEntity core = (OrbitalBlockEntity) space.getBlockEntity(corePos);
        helper.assertTrue(WarpCoreLogic.complete(core), "Original warp-core frame did not form");
        helper.assertTrue(
                WarpCoreLogic.input(core).getBlockPos().getY() == corePos.getY() + 2,
                "Warp-core input hatch was mirrored below its controller");
        PortBlockEntity input = WarpCoreLogic.input(core);
        input.inventory.setStackInSlot(
                0,
                new ItemStack(
                        ProcessingRegistry.PART_ITEMS.get("dilithium_crystal").get(), 3));
        WarpCoreLogic.refuel(core);
        helper.assertTrue(
                station.fuel == WarpCoreLogic.MAX_FUEL
                        && input.inventory.getStackInSlot(0).getCount() == 1,
                "Warp core exceeded station fuel cap or consumed an extra crystal");
        CompoundTag savedGalaxy = galaxy.save(new CompoundTag(), space.registryAccess());
        GalaxyData restoredGalaxy = GalaxyData.load(savedGalaxy, space.registryAccess());
        helper.assertTrue(
                restoredGalaxy.stations.get(stationId).fuel == WarpCoreLogic.MAX_FUEL
                        && restoredGalaxy.stations.get(stationId).warpCores.length == 1,
                "Warp fuel or formed-core location was lost on station reload");
        BlockPos rim =
                TestMultiblocks.at(space, "warp_core", corePos, Direction.NORTH).position(2, 0, 0);
        space.removeBlock(rim, false);
        helper.assertTrue(!WarpCoreLogic.complete(core), "Broken warp-core frame stayed formed");
        core.tick();
        helper.assertTrue(station.warpCores.length == 0, "Broken warp core remained registered on the station");
        space.setBlock(rim, ProcessingRegistry.part("titanium_block").defaultBlockState(), 2);
        core.tick();
        helper.assertTrue(station.warpCores.length == 1, "Repaired warp core did not register again");
        space.removeBlock(corePos, false);
        helper.assertTrue(
                station.warpCores.length == 0, "Removed warp-core controller remained registered on the station");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 1200)
    public static void configuredPadSizePacksAndDeploysLargeStation(GameTestHelper helper)
            throws ReflectiveOperationException {
        var level = helper.getLevel();
        Field field = AdvancedRocketryConfig.class.getDeclaredField("STATION_PAD_SIZE");
        field.setAccessible(true);
        var setting = (ModConfigSpec.IntValue) field.get(null);
        int previous = setting.get();
        int size = 25, height = 9;
        BlockPos origin = helper.absolutePos(new BlockPos(3, 3, 3)).atY(200);
        BlockPos corner = new BlockPos(size - 1, height - 1, size - 1);
        BlockPos builderPos = origin.offset(-1, 0, 1);
        for (int x = -1; x <= size; x++) for (int z = -1; z <= size; z++) level.getChunkAt(origin.offset(x, 0, z));
        try {
            for (int x = 0; x < size; x++)
                for (int z = 0; z < size; z++)
                    level.setBlock(
                            origin.offset(x, -1, z),
                            RocketRegistry.PARTS.get("launch_pad").get().defaultBlockState(),
                            2);
            for (int y = 0; y < height; y++)
                level.setBlock(
                        origin.offset(-1, y, 0),
                        MachinePorts.STRUCTURE_TOWER.get().defaultBlockState(),
                        2);
            level.setBlock(origin, OrbitalRegistry.HATCH.get().defaultBlockState(), 2);
            level.setBlock(origin.offset(17, 0, 3), Blocks.GOLD_BLOCK.defaultBlockState(), 2);
            level.setBlock(origin.offset(corner), Blocks.IRON_BLOCK.defaultBlockState(), 2);
            level.setBlock(
                    builderPos,
                    RocketRegistry.PARTS.get("station_builder").get().defaultBlockState(),
                    2);
            RocketBlockEntity builder = (RocketBlockEntity) level.getBlockEntity(builderPos);
            builder.energy.receiveEnergy(1000, false);
            builder.stationInventory.setStackInSlot(0, new ItemStack(OrbitalRegistry.HATCH.get()));
            builder.stationInventory.setStackInSlot(1, new ItemStack(OrbitalRegistry.STATION_CHIP.get()));
            setting.set(16);
            StationAssembly.pack(builder, FakePlayerFactory.getMinecraft(level));
            helper.assertTrue(
                    builder.stationInventory.getStackInSlot(2).isEmpty()
                            && level.getBlockState(origin.offset(corner)).is(Blocks.IRON_BLOCK),
                    "Default pad limit accepted a 25 by 25 station");
            setting.set(size);
            StationAssembly.pack(builder, FakePlayerFactory.getMinecraft(level));
            ItemStack packed = builder.stationInventory.getStackInSlot(2).copy();
            helper.assertTrue(!packed.isEmpty(), "Large station was not packed: " + builder.status);
            BlockPos hatchPos = origin.offset(2, 0, 2);
            level.setBlock(hatchPos, OrbitalRegistry.HATCH.get().defaultBlockState(), 2);
            OrbitalBlockEntity hatch = (OrbitalBlockEntity) level.getBlockEntity(hatchPos);
            hatch.inventory.setStackInSlot(0, packed);
            RocketStructure rocket = new RocketStructure();
            rocket.cells.add(new RocketStructure.Cell(
                    BlockPos.ZERO,
                    OrbitalRegistry.HATCH.get().defaultBlockState(),
                    hatch.saveWithFullMetadata(level.registryAccess())));
            hatch.inventory.setStackInSlot(0, ItemStack.EMPTY);
            level.removeBlock(hatchPos, false);
            helper.assertTrue(StationLogic.deployCargo(level, rocket, hatchPos) == 1, "Large station did not deploy");
            var galaxy = GalaxyData.get(level.getServer());
            var record = galaxy.stations.get(StationLink.read(packed));
            var space = PlanetRuntime.create(level.getServer(), galaxy.planets.get(GalaxyData.SPACE_ID));
            BlockPos deployed = new BlockPos(record.x, record.y, record.z);
            helper.assertTrue(
                    space.getBlockState(deployed).is(OrbitalRegistry.HATCH.get())
                            && space.getBlockState(deployed.offset(17, 0, 3)).is(Blocks.GOLD_BLOCK)
                            && space.getBlockState(deployed.offset(corner)).is(Blocks.IRON_BLOCK),
                    "Blocks beyond the original 16 by 16 bounds were misplaced");
        } finally {
            setting.set(previous);
            for (int x = -1; x < size; x++)
                for (int z = 0; z < size; z++)
                    for (int y = -1; y < height; y++) level.removeBlock(origin.offset(x, y, z), false);
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 1200)
    public static void packedStationDeploysIntoSpace(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos origin = helper.absolutePos(new BlockPos(3, 3, 3));
        for (int x = 0; x < 3; x++)
            for (int z = 0; z < 3; z++)
                level.setBlock(
                        origin.offset(x, -1, z),
                        RocketRegistry.PARTS.get("launch_pad").get().defaultBlockState(),
                        2);
        for (int y = 0; y < 5; y++)
            level.setBlock(
                    origin.offset(-1, y, 0), MachinePorts.STRUCTURE_TOWER.get().defaultBlockState(), 2);
        level.setBlock(origin, OrbitalRegistry.HATCH.get().defaultBlockState(), 2);
        level.setBlock(origin.offset(1, 0, 0), Blocks.IRON_BLOCK.defaultBlockState(), 2);
        BlockPos builderPos = origin.offset(-1, 0, 1);
        level.setBlock(
                builderPos, RocketRegistry.PARTS.get("station_builder").get().defaultBlockState(), 2);
        RocketBlockEntity builder = (RocketBlockEntity) level.getBlockEntity(builderPos);
        builder.energy.receiveEnergy(1000, false);
        builder.stationInventory.setStackInSlot(0, new ItemStack(OrbitalRegistry.HATCH.get()));
        builder.stationInventory.setStackInSlot(1, new ItemStack(OrbitalRegistry.STATION_CHIP.get()));
        StationAssembly.pack(builder, FakePlayerFactory.getMinecraft(level));
        ItemStack module = builder.stationInventory.getStackInSlot(2);
        helper.assertTrue(!module.isEmpty(), "Station assembler did not pack its pad contents: " + builder.status);
        helper.assertTrue(
                builder.stationInventory.getStackInSlot(0).isEmpty()
                        && builder.stationInventory.getStackInSlot(1).isEmpty()
                        && StationLink.read(builder.stationInventory.getStackInSlot(3)) > 0,
                "Station assembler did not consume inputs and program its output chip");
        long id = StationLink.read(module);
        helper.assertTrue(
                id > 0 && level.isEmptyBlock(origin) && level.isEmptyBlock(origin.offset(1, 0, 0)),
                "Station packing did not remove the captured blocks");
        BlockPos hatchPos = helper.absolutePos(new BlockPos(12, 3, 3));
        level.setBlock(hatchPos, OrbitalRegistry.HATCH.get().defaultBlockState(), 2);
        OrbitalBlockEntity hatch = (OrbitalBlockEntity) level.getBlockEntity(hatchPos);
        hatch.inventory.setStackInSlot(0, module.copy());
        RocketStructure rocket = new RocketStructure();
        rocket.cells.add(new RocketStructure.Cell(
                BlockPos.ZERO,
                OrbitalRegistry.HATCH.get().defaultBlockState(),
                hatch.saveWithFullMetadata(level.registryAccess())));
        RocketStructure restored = RocketStructure.load(rocket.save(true));
        helper.assertTrue(
                StationLogic.deployCargo(level, restored, hatchPos) == 1,
                "Rocket could not deploy packed station module");
        helper.assertTrue(
                StationLogic.deployCargo(level, restored, hatchPos) == 0, "Station module was deployed twice");
        var record = GalaxyData.get(level.getServer()).stations.get(id);
        var space = PlanetRuntime.create(
                level.getServer(), GalaxyData.get(level.getServer()).planets.get(GalaxyData.SPACE_ID));
        BlockPos stationPos = new BlockPos(record.x, 120, record.z);
        helper.assertTrue(record.deployed && record.orbitPlanet == 0, "Station orbit was not saved");
        helper.assertTrue(
                record.radius == AdvancedRocketryConfig.stationBuildRadius()
                        && StationLogic.at(GalaxyData.get(level.getServer()), space, stationPos.offset(500, 0, 500))
                                == record,
                "New station did not retain its configurable build radius");
        helper.assertTrue(
                space.getBlockState(stationPos).is(OrbitalRegistry.HATCH.get())
                        && space.getBlockState(stationPos.east()).is(Blocks.IRON_BLOCK),
                "Station blocks were not restored in space");
        TransferSaves.flush(level.getServer());
        String stored = space.getChunkSource()
                .chunkMap
                .read(ChunkPos.containing(stationPos))
                .join()
                .orElseThrow()
                .toString();
        helper.assertTrue(
                stored.contains("minecraft:iron_block"), "Station blocks were not on disk with their galaxy record");
        helper.succeed();
    }

    private static RocketStructure hatchWith(ServerLevel level, ItemStack payload) {
        RocketStructure rocket = new RocketStructure();
        var hatch = new RocketStructure.Cell(
                BlockPos.ZERO, OrbitalRegistry.HATCH.get().defaultBlockState(), new CompoundTag());
        OrbitalInventory.setHatchPayload(hatch, level.registryAccess(), payload);
        rocket.cells.add(hatch);
        return rocket;
    }

    private static long packedStation(GalaxyData galaxy, RocketStructure module) {
        Station station = new Station();
        station.structure = module.save(true);
        return galaxy.newStation(station);
    }

    private static ItemStack stationItem(long id) {
        ItemStack item = new ItemStack(OrbitalRegistry.STATION.get());
        item.set(ModComponents.STATION_LINK, new StationLink(id));
        return item;
    }

    private static GalaxyData galaxyOnDisk(ServerLevel level) throws IOException {
        var file = level.getServer()
                .storageSource
                .getDimensionPath(Level.OVERWORLD)
                .resolve("data/adv_rocketry/galaxy.dat");
        return GalaxyData.load(
                NbtIo.readCompressed(file, NbtAccounter.unlimitedHeap()).getCompoundOrEmpty("data"),
                level.registryAccess());
    }

    @GameTest(template = "empty")
    public static void deployedCargoIsRecordedOnDiskWithoutADimensionChange(GameTestHelper helper) throws IOException {
        var level = helper.getLevel();
        var galaxy = GalaxyData.get(level.getServer());
        var module = new RocketStructure();
        module.width = module.depth = module.height = 1;
        module.cells.add(
                new RocketStructure.Cell(BlockPos.ZERO, Blocks.IRON_BLOCK.defaultBlockState(), new CompoundTag()));
        long station = packedStation(galaxy, module);
        BlockPos launch = helper.absolutePos(new BlockPos(2, 2, 2));
        helper.assertTrue(
                StationLogic.deployCargo(level, hatchWith(level, stationItem(station)), launch) == 1,
                "The station did not deploy");
        TransferSaves.flush(level.getServer());
        var saved = galaxyOnDisk(level).stations.get(station);
        Satellite record = new Satellite();
        record.type = SatelliteType.OPTICAL;
        long satellite = galaxy.newSatellite(record);
        ItemStack payload = new ItemStack(OrbitalRegistry.SATELLITE.get());
        payload.set(ModComponents.SATELLITE, new SatelliteProperties(satellite, SatelliteType.OPTICAL, 0, 0, 0));
        helper.assertTrue(
                SatelliteLogic.deployCargo(level, hatchWith(level, payload), launch) == 1,
                "The satellite did not deploy");
        TransferSaves.flush(level.getServer());
        var savedSatellite = galaxyOnDisk(level).satellites.get(satellite);
        galaxy.stations.remove(station);
        galaxy.satellites.remove(satellite);
        galaxy.setDirty();
        helper.assertTrue(saved != null && saved.deployed, "A deployed station was not recorded on disk");
        helper.assertTrue(
                savedSatellite != null && savedSatellite.deployed, "A deployed satellite was not recorded on disk");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void deployingStationKeepsItemsAlreadyAtItsSite(GameTestHelper helper) {
        var level = helper.getLevel();
        var galaxy = GalaxyData.get(level.getServer());
        var space = PlanetRuntime.create(level.getServer(), galaxy.planets.get(GalaxyData.SPACE_ID));
        var module = new RocketStructure();
        module.width = module.depth = module.height = 1;
        module.cells.add(new RocketStructure.Cell(BlockPos.ZERO, Blocks.CHEST.defaultBlockState(), new CompoundTag()));
        long id = packedStation(galaxy, module);
        int radius = AdvancedRocketryConfig.stationBuildRadius();
        BlockPos site = new BlockPos(
                radius / 2 + (int) (id % 100) * 2 * radius, 120, radius / 2 + (int) (id / 100) * 2 * radius);
        space.getChunkAt(site);
        space.setBlock(site, Blocks.CHEST.defaultBlockState(), 2);
        ChestBlockEntity chest = (ChestBlockEntity) space.getBlockEntity(site);
        chest.setItem(4, new ItemStack(Items.DIAMOND, 7));
        BlockPos launch = helper.absolutePos(new BlockPos(2, 2, 2));
        var rocket = hatchWith(level, stationItem(id));
        int blocked = StationLogic.deployCargo(level, rocket, launch);
        int kept = space.getBlockEntity(site) instanceof ChestBlockEntity found
                ? found.getItem(4).getCount()
                : 0;
        chest.clearContent();
        int deployed = StationLogic.deployCargo(level, rocket, launch);
        space.removeBlock(site, false);
        galaxy.stations.remove(id);
        galaxy.setDirty();
        helper.assertTrue(blocked == 0 && kept == 7, "A deploying station replaced a chest with items in it");
        helper.assertTrue(deployed == 1, "A station could not deploy over its own empty chest");
        helper.succeed();
    }
}
