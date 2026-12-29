package advRocketry.orbit;

import advRocketry.ModComponents;
import advRocketry.processing.MachinePorts;
import advRocketry.processing.PortBlockEntity;
import advRocketry.processing.ProcessingRegistry;
import advRocketry.rocket.RocketEntity;
import advRocketry.rocket.RocketRegistry;
import advRocketry.rocket.RocketStructure;
import advRocketry.space.GalaxyData;
import advRocketry.testing.GameTest;
import advRocketry.testing.GameTestHolder;
import advRocketry.util.TagIo;
import net.minecraft.core.BlockPos;
import net.minecraft.core.QuartPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.ItemStackHandler;

@GameTestHolder("adv_rocketry")
public final class OrbitalTests {

    @GameTest(template = "empty")
    public static void biomeChangerConsumesOrbitalEnergyAndChangesRealBiome(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        GalaxyData galaxy = GalaxyData.get(level.getServer());
        Satellite satellite = new Satellite();
        satellite.type = SatelliteType.byName("biome_changer");
        satellite.deployed = true;
        satellite.orbitPlanet = GalaxyData.EARTH_ID;
        satellite.powerStorage = 2500;
        satellite.energy = 2500;
        satellite.lastTick = level.getGameTime();
        long id = galaxy.newSatellite(satellite);
        BlockPos center = helper.absolutePos(new BlockPos(8, 3, 8)).atY(200);
        helper.assertTrue(
                BiomeChangerLogic.start(level, id, center, "minecraft:desert").getContents()
                                instanceof TranslatableContents contents
                        && contents.getKey().endsWith(".queued"),
                "Linked biome changer would not queue a valid job");
        BiomeChangerLogic.run(level.getServer());
        Satellite record = galaxy.satellites.get(id);
        int x = record.biomeJob.x, z = record.biomeJob.z;
        helper.assertTrue(
                record.biomeJob.index == 1 && record.energy == 580,
                "Biome changer did not charge 120 FE per original block");
        helper.assertTrue(
                level.getChunk(x >> 4, z >> 4)
                        .getNoiseBiome(QuartPos.fromBlock(x), QuartPos.fromBlock(center.getY()), QuartPos.fromBlock(z))
                        .unwrapKey()
                        .orElseThrow()
                        .identifier()
                        .toString()
                        .equals("minecraft:desert"),
                "Biome changer did not alter the world biome");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void asteroidMissionReturnsRocketWithPersistentCargo(GameTestHelper helper) {
        var level = helper.getLevel();
        var galaxy = GalaxyData.get(level.getServer());
        RocketStructure ship = new RocketStructure();
        ship.drillingPower = .02f;
        CompoundTag chipData = new CompoundTag();
        ItemStack chip = new ItemStack(OrbitalRegistry.ASTEROID_CHIP.get());
        AsteroidChipItem.program(chip, "adv_rocketry:small", 12345);
        AsteroidChipItem.addData(chip, ResearchType.OPTICAL, 1000);
        AsteroidChipItem.addData(chip, ResearchType.COMPOSITION, 1000);
        var contents = new ItemStackHandler(1);
        contents.setStackInSlot(0, chip);
        chipData.put("guidance_inventory", TagIo.save(contents, level.registryAccess()));
        ship.cells.add(new RocketStructure.Cell(
                BlockPos.ZERO,
                RocketRegistry.PARTS.get("guidance_computer").get().defaultBlockState(),
                chipData));
        RocketEntity rocket = RocketRegistry.ROCKET.get().create(level, EntitySpawnReason.COMMAND);
        helper.assertTrue(rocket != null, "Rocket entity was not registered");
        BlockPos origin = helper.absolutePos(new BlockPos(5, 3, 5));
        rocket.initialize(ship, origin);
        helper.assertTrue(MiningMission.begin(level, rocket, chip), "Mining mission did not start");
        Mission mission = galaxy.miningMissions.values().stream()
                .reduce((first, second) -> second)
                .orElseThrow();
        helper.assertTrue(mission.duration == 18000, "Original drill power did not determine mission duration");
        Mission reloaded = Mission.load(mission.save());
        helper.assertTrue(
                reloaded.asteroid != null && reloaded.asteroid.id().equals(mission.asteroidId),
                "Mission did not snapshot its asteroid definition");
        mission = reloaded;
        mission.asteroidId = "removed_after_launch";
        helper.assertTrue(MiningMission.finish(level, mission), "Mining mission did not return the rocket");
        helper.assertTrue(
                !AsteroidCatalog.harvest(
                                AsteroidCatalog.get(helper.getLevel().registryAccess(), "adv_rocketry:small"),
                                12345,
                                1000,
                                1000)
                        .isEmpty(),
                "Original asteroid harvest was empty");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void satelliteBuildLaunchAndPersistence(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos builderPos = helper.absolutePos(new BlockPos(3, 3, 3));
        level.setBlock(builderPos, OrbitalRegistry.BUILDER.get().defaultBlockState(), 2);
        OrbitalBlockEntity builder = (OrbitalBlockEntity) level.getBlockEntity(builderPos);
        builder.inventory.setStackInSlot(7, new ItemStack(OrbitalRegistry.SATELLITE.get()));
        builder.inventory.setStackInSlot(
                0,
                new ItemStack(
                        ProcessingRegistry.PART_ITEMS.get("optical_sensor").get()));
        builder.inventory.setStackInSlot(1, new ItemStack(OrbitalRegistry.LARGE_SOLAR_PANEL.get()));
        builder.inventory.setStackInSlot(
                2,
                new ItemStack(
                        ProcessingRegistry.PART_ITEMS.get("advanced_battery").get()));
        builder.inventory.setStackInSlot(3, new ItemStack(OrbitalRegistry.DATA_UNIT.get()));
        builder.inventory.setStackInSlot(8, new ItemStack(OrbitalRegistry.SATELLITE_CHIP.get()));
        level.setBlock(
                builderPos.below(), MachinePorts.BLOCK_ENERGY_INPUT_BLOCK.get().defaultBlockState(), 2);
        PortBlockEntity builderPower = (PortBlockEntity) level.getBlockEntity(builderPos.below());
        builderPower.energyStorage.receiveEnergy(1000, false);
        helper.assertTrue(SatelliteBuilderLogic.build(builder), "Original component recipe did not assemble satellite");
        helper.assertTrue(
                !SatelliteBuilderLogic.build(builder), "Builder accepted a second job while the first was running");
        for (int tick = 0; tick < 50; tick++) builder.tick();
        helper.assertTrue(
                builder.builderProgress == 51
                        && builderPower.energyStorage.getEnergyStored() == 500
                        && builder.inventory.getStackInSlot(9).isEmpty(),
                "Builder did not draw 10 FE per tick during assembly");
        helper.assertTrue(
                builder.inventory.extractItem(10, 1, false).isEmpty(), "Automation extracted an unfinished satellite");
        CompoundTag savedBuilder = builder.saveWithFullMetadata(level.registryAccess());
        builder.builderProgress = 0;
        builder.inventory.setStackInSlot(10, ItemStack.EMPTY);
        TagIo.load(builder, savedBuilder, level.registryAccess());
        helper.assertTrue(
                builder.builderProgress == 51 && SatelliteItem.assembled(builder.inventory.getStackInSlot(10)),
                "Builder lost its unfinished job on reload");
        builderPower.energyStorage.consume(500, false);
        builder.tick();
        helper.assertTrue(builder.builderProgress == 51, "Builder progressed without power");
        builderPower.energyStorage.receiveEnergy(500, false);
        for (int tick = 50; tick < 100; tick++) builder.tick();
        ItemStack payload = builder.inventory.getStackInSlot(9);
        helper.assertTrue(SatelliteItem.assembled(payload), "Builder did not produce an assembled chassis");
        helper.assertTrue(
                payload.get(ModComponents.SATELLITE).powerStorage() == 40720,
                "Advanced battery lost forty-thousand storage plus the original 720 base buffer");
        helper.assertTrue(
                OrbitalRegistry.storage(new ItemStack(
                                ProcessingRegistry.PART_ITEMS.get("battery").get()))
                        == 10000,
                "Basic battery capacity changed");
        long id = payload.get(ModComponents.SATELLITE).id();
        helper.assertTrue(
                id > 0 && SatelliteLink.read(builder.inventory.getStackInSlot(8)) == id,
                "Satellite ID chip was not programmed");
        helper.assertTrue(
                builderPower.energyStorage.getEnergyStored() == 0,
                "Builder did not draw assembly power from its input hatch");
        builder.inventory.setStackInSlot(9, ItemStack.EMPTY);
        builder.inventory.setStackInSlot(11, new ItemStack(OrbitalRegistry.STATION_CHIP.get()));
        helper.assertTrue(!SatelliteBuilderLogic.copyChip(builder), "Builder copied an ID to a mismatched chip");
        builder.inventory.setStackInSlot(11, new ItemStack(OrbitalRegistry.SATELLITE_CHIP.get()));
        builderPower.energyStorage.receiveEnergy(1000, false);
        helper.assertTrue(
                SatelliteBuilderLogic.copyChip(builder), "Builder could not copy a programmed satellite chip");
        helper.assertTrue(builder.inventory.getStackInSlot(9).isEmpty(), "Chip copy appeared before processing");
        for (int tick = 0; tick < 100; tick++) builder.tick();
        helper.assertTrue(
                SatelliteLink.read(builder.inventory.getStackInSlot(9)) == id, "Copied satellite chip lost its ID");
        ItemStack programmedChip = builder.inventory.getStackInSlot(8).copy();
        builder.inventory.setStackInSlot(9, ItemStack.EMPTY);
        builder.inventory.setStackInSlot(8, payload.copy());
        builder.inventory.setStackInSlot(11, new ItemStack(OrbitalRegistry.SATELLITE_CHIP.get()));
        builderPower.energyStorage.receiveEnergy(1000, false);
        helper.assertTrue(SatelliteBuilderLogic.copyChip(builder), "Builder could not copy an assembled satellite ID");
        for (int tick = 0; tick < 100; tick++) builder.tick();
        helper.assertTrue(
                SatelliteLink.read(builder.inventory.getStackInSlot(9)) == id,
                "Copied satellite ID did not match its chassis");
        builder.inventory.setStackInSlot(8, programmedChip);
        CompoundTag olderInventory = builder.saveWithFullMetadata(level.registryAccess());
        olderInventory.getCompoundOrEmpty("inventory").putInt("Size", 10);
        TagIo.load(builder, olderInventory, level.registryAccess());
        helper.assertTrue(builder.inventory.getSlots() == 12, "Old builder save lost new slots");
        BlockPos hatchPos = helper.absolutePos(new BlockPos(5, 3, 3));
        level.setBlock(hatchPos, OrbitalRegistry.HATCH.get().defaultBlockState(), 2);
        OrbitalBlockEntity hatch = (OrbitalBlockEntity) level.getBlockEntity(hatchPos);
        hatch.inventory.setStackInSlot(0, payload.copy());
        RocketStructure structure = new RocketStructure();
        structure.cells.add(new RocketStructure.Cell(
                BlockPos.ZERO,
                OrbitalRegistry.HATCH.get().defaultBlockState(),
                hatch.saveWithFullMetadata(level.registryAccess())));
        RocketStructure restored = RocketStructure.load(structure.save(true));
        helper.assertTrue(
                SatelliteLogic.deployCargo(level, restored, hatchPos) == 1,
                "Rocket did not deploy the satellite in orbit");
        helper.assertTrue(
                SatelliteLogic.deployCargo(level, restored, hatchPos) == 0, "Satellite payload was deployed twice");
        var record = GalaxyData.get(level.getServer()).satellites.get(id);
        helper.assertTrue(record.deployed && record.orbitPlanet == 0, "Satellite orbit was not saved");
        SatelliteLogic.advance(GalaxyData.get(level.getServer()), id, level.getGameTime() + 1000);
        helper.assertTrue(
                GalaxyData.get(level.getServer()).satellites.get(id).data > 0,
                "Powered optical satellite did not collect distance data");
        BlockPos terminalPos = helper.absolutePos(new BlockPos(8, 3, 3));
        level.setBlock(terminalPos, OrbitalRegistry.TERMINAL.get().defaultBlockState(), 2);
        OrbitalBlockEntity terminal = (OrbitalBlockEntity) level.getBlockEntity(terminalPos);
        terminal.inventory.setStackInSlot(0, builder.inventory.getStackInSlot(8).copy());
        terminal.inventory.setStackInSlot(1, new ItemStack(OrbitalRegistry.DATA_UNIT.get()));
        terminal.energy.receiveEnergy(10, false);
        helper.assertTrue(SatelliteTerminalLogic.transferData(terminal), "Satellite terminal could not download data");
        helper.assertTrue(
                DataUnitItem.research(terminal.inventory.getStackInSlot(1)).amount() > 0,
                "Data unit did not retain downloaded satellite data");
        helper.succeed();
    }
}
