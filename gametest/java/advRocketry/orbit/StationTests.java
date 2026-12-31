package advRocketry.orbit;

import advRocketry.AdvancedRocketryConfig;
import advRocketry.processing.MachinePorts;
import advRocketry.processing.ProcessingFluids;
import advRocketry.rocket.RocketBlockEntity;
import advRocketry.rocket.RocketEntity;
import advRocketry.rocket.RocketRegistry;
import advRocketry.rocket.RocketStructure;
import advRocketry.rocket.TransferSaves;
import advRocketry.space.GalaxyData;
import advRocketry.space.PlanetRuntime;
import advRocketry.testing.EntityTags;
import advRocketry.testing.GameTest;
import advRocketry.testing.GameTestHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

@GameTestHolder("adv_rocketry")
public final class StationTests {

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
        helper.assertTrue(
                DockingPortLogic.attach(space, galaxy, module, 0) == 0, "A second module was docked over the first");
        helper.assertTrue(
                DockingPortLogic.attach(space, galaxy, module, 0, true) == stationId,
                "A module placed before a crash was not recognised");
        space.setBlock(destination.below(), Blocks.STONE.defaultBlockState(), 2);
        helper.assertTrue(
                DockingPortLogic.attach(space, galaxy, module, 0, true) == 0, "A module was docked into other blocks");
        helper.succeed();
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
        TransferSaves.flush(level.getServer());
        String site = level.getChunkSource()
                .chunkMap
                .read(ChunkPos.containing(builder.getBlockPos()))
                .join()
                .orElseThrow()
                .toString();
        helper.assertTrue(
                site.contains("station_builder") && site.contains("station_link"),
                "The packed station was not on disk with its builder");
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
}
