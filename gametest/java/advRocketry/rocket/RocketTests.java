package advRocketry.rocket;

import advRocketry.processing.MachinePorts;
import advRocketry.processing.PortBlockEntity;
import advRocketry.processing.ProcessingFluids;
import advRocketry.processing.ProcessingRegistry;
import advRocketry.space.GalaxyData;
import advRocketry.space.PlanetRuntime;
import advRocketry.testing.EntityTags;
import advRocketry.testing.GameTest;
import advRocketry.testing.GameTestHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.transfer.transaction.Transaction;

@GameTestHolder("adv_rocketry")
public final class RocketTests {

    @GameTest(template = "empty", timeoutTicks = 4000)
    public static void rocketCompletesPlanetTransferAfterReload(GameTestHelper helper) {
        var level = helper.getLevel();
        RocketStructure structure = new RocketStructure();
        structure.cells.add(new RocketStructure.Cell(
                BlockPos.ZERO, RocketRegistry.PARTS.get("rocket_motor").get().defaultBlockState(), new CompoundTag()));
        structure.thrust = 1000;
        structure.consumption = 1;
        structure.capacity = 10000;
        structure.destination = 1;
        RocketEntity rocket = RocketRegistry.ROCKET.get().create(level, EntitySpawnReason.COMMAND);
        rocket.initialize(structure, helper.absolutePos(new BlockPos(8, 990, 8)));
        helper.assertTrue(
                rocket.fluids.fill(
                                new FluidStack(
                                        ProcessingFluids.DEFINITIONS
                                                .get("rocket_fuel")
                                                .source
                                                .get(),
                                        10000),
                                IFluidHandler.FluidAction.EXECUTE)
                        == 10000,
                "Empty rocket tanks rejected their propellant");
        CompoundTag saved = EntityTags.saveWithoutId(rocket, rocket.level().registryAccess());
        saved.putInt("flight", 1);
        saved.putDouble("vertical_speed", 5);
        EntityTags.load(rocket, rocket.level().registryAccess(), saved);
        level.addFreshEntity(rocket);
        var uuid = rocket.getUUID();
        var moon = PlanetRuntime.create(
                level.getServer(), GalaxyData.get(level.getServer()).planets.get(1));
        moon.getChunkAt(rocket.blockPosition());
        helper.succeedWhen(() -> {
            var landed = moon.getEntity(uuid);
            helper.assertTrue(
                    landed instanceof RocketEntity,
                    "Rocket has not reached Luna; ticks="
                            + rocket.tickCount
                            + ", height="
                            + rocket.getY()
                            + ", flight="
                            + rocket.flight()
                            + ", removed="
                            + rocket.isRemoved()
                            + ", level="
                            + rocket.level().dimension().identifier()
                            + ", target="
                            + rocket.structure().destination
                            + ", fuel="
                            + rocket.propellant());
            RocketEntity transferred = (RocketEntity) landed;
            helper.assertTrue(
                    transferred.flight() == 0,
                    "Rocket has not completed landing: y="
                            + transferred.getY()
                            + ", ticks="
                            + transferred.tickCount
                            + ", flight="
                            + transferred.flight()
                            + ", moonTime="
                            + moon.getGameTime()
                            + ", earthTime="
                            + level.getGameTime()
                            + ", chunk="
                            + moon.getChunkSource()
                                    .hasChunk(
                                            transferred.chunkPosition().x(),
                                            transferred.chunkPosition().z())
                            + ", worldTick="
                            + (level.getServer().getTickTime(moon.dimension()) != null)
                            + ", entityTicking="
                            + moon.getChunkSource()
                                    .chunkMap
                                    .getDistanceManager()
                                    .inEntityTickingRange(
                                            transferred.chunkPosition().pack()));
            helper.assertTrue(
                    transferred.structure().destination == GalaxyData.EARTH_ID, "Return destination was not retained");
            helper.assertTrue(
                    transferred.propellant() < 10000 && transferred.propellant() > 9000,
                    "Flight fuel consumption was lost or excessive");
            transferred.discard();
        });
    }

    @GameTest(template = "empty")
    public static void assembledRocketPreservesCargoAndFuel(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos origin = helper.absolutePos(new BlockPos(5, 3, 5));
        for (int x = 0; x < 3; x++)
            for (int z = 0; z < 3; z++)
                level.setBlock(
                        origin.offset(x, -1, z),
                        RocketRegistry.PARTS.get("launch_pad").get().defaultBlockState(),
                        2);
        for (int y = 0; y < 10; y++)
            level.setBlock(
                    origin.offset(-1, y, 0), MachinePorts.STRUCTURE_TOWER.get().defaultBlockState(), 2);
        level.setBlock(
                origin, RocketRegistry.PARTS.get("advanced_rocket_motor").get().defaultBlockState(), 2);
        for (int y = 1; y <= 6; y++) {
            BlockPos pos = origin.offset(0, y, 0);
            level.setBlock(pos, RocketRegistry.PARTS.get("fuel_tank").get().defaultBlockState(), 2);
            ((RocketBlockEntity) level.getBlockEntity(pos))
                    .tank.fill(
                            new FluidStack(
                                    ProcessingFluids.DEFINITIONS
                                            .get("rocket_fuel")
                                            .source
                                            .get(),
                                    1000),
                            IFluidHandler.FluidAction.EXECUTE);
        }
        level.setBlock(
                origin.offset(0, 7, 0),
                RocketRegistry.PARTS.get("guidance_computer").get().defaultBlockState(),
                2);
        level.setBlock(
                origin.offset(1, 0, 0), RocketRegistry.PARTS.get("seat").get().defaultBlockState(), 2);
        level.setBlock(
                origin.offset(2, 0, 0), ProcessingRegistry.part("gas_intake").defaultBlockState(), 2);
        BlockPos cargo = origin.offset(1, 1, 0);
        level.setBlock(cargo, MachinePorts.BLOCK_ITEM_INPUT_BLOCK.get().defaultBlockState(), 2);
        ((PortBlockEntity) level.getBlockEntity(cargo)).inventory.setStackInSlot(0, new ItemStack(Items.DIAMOND, 3));
        BlockPos builderPos = origin.offset(-1, 0, 1);
        level.setBlock(
                builderPos, RocketRegistry.PARTS.get("rocket_builder").get().defaultBlockState(), 2);
        RocketBlockEntity builder = (RocketBlockEntity) level.getBlockEntity(builderPos);
        builder.energy.receiveEnergy(12000, false);
        builder.beginAssembly();
        helper.assertTrue(builder.buildRemaining > 0, "Rocket build timer did not start");
        int buildTicks = builder.buildTotal;
        helper.assertTrue(
                builder.saveWithFullMetadata(level.registryAccess()).getIntOr("build_remaining", 0) == buildTicks,
                "Rocket build timer was not persisted");
        for (int tick = 0; tick < buildTicks; tick++) builder.tick();
        var rockets = level.getEntitiesOfClass(RocketEntity.class, new AABB(origin).inflate(16));
        helper.assertTrue(rockets.size() == 1, "Assembly failed: " + builder.status);
        RocketEntity rocket = rockets.getFirst();
        helper.assertTrue(level.isEmptyBlock(cargo), "Cargo hatch was not removed from world");
        helper.assertTrue(rocket.propellant() == 6000, "Filled tanks were lost during assembly");
        helper.assertTrue(
                rocket.structure().intakePower == 10,
                "Original gas intake power was not captured in the packed rocket");
        helper.assertTrue(
                rocket.fluids.fill(
                                new FluidStack(
                                        ProcessingFluids.DEFINITIONS
                                                .get("oxygen")
                                                .source
                                                .get(),
                                        1000),
                                IFluidHandler.FluidAction.EXECUTE)
                        == 0,
                "Monopropellant rocket accepted oxygen");
        helper.assertTrue(
                builder.energy.getEnergyStored() == 12000 - buildTicks * 100,
                "Timed assembly did not charge 100 FE per tick");
        CompoundTag saved = EntityTags.saveWithoutId(rocket, rocket.level().registryAccess());
        rocket.discard();
        RocketEntity restored = RocketRegistry.ROCKET.get().create(level, EntitySpawnReason.COMMAND);
        EntityTags.load(restored, restored.level().registryAccess(), saved);
        level.addFreshEntity(restored);
        helper.assertTrue(
                restored.propellant() == 6000
                        && restored.fluids
                                .getFluidInTank(0)
                                .is(ProcessingFluids.DEFINITIONS
                                        .get("rocket_fuel")
                                        .source
                                        .get())
                        && restored.structure().cells.size() == 11
                        && restored.structure().intakePower == 10,
                "Rocket state changed on reload");
        helper.assertTrue(
                restored.launchFrom(builder), "Builder could not launch a linked uncrewed rocket after reload");
        helper.assertTrue(restored.flight() == 1, "Uncrewed launch did not start ascent");
        restored.tick();
        CompoundTag inFlight =
                EntityTags.saveWithoutId(restored, restored.level().registryAccess());
        helper.assertTrue(
                inFlight.getDoubleOr("primary_fuel_carry", 0D) == .5,
                "A partial millibucket of rocket-fuel consumption was rounded away");
        RocketEntity reloadedFlight = RocketRegistry.ROCKET.get().create(level, EntitySpawnReason.COMMAND);
        EntityTags.load(reloadedFlight, reloadedFlight.level().registryAccess(), inFlight);
        helper.assertTrue(
                EntityTags.saveWithoutId(reloadedFlight, reloadedFlight.level().registryAccess())
                                .getDoubleOr("primary_fuel_carry", 0)
                        == .5,
                "Partial fuel consumption did not survive a flight reload");
        restored.discard();
        restored = RocketRegistry.ROCKET.get().create(level, EntitySpawnReason.COMMAND);
        EntityTags.load(restored, restored.level().registryAccess(), saved);
        level.addFreshEntity(restored);
        restored.disassemble(helper.makeMockPlayer(GameType.SURVIVAL));
        helper.assertTrue(restored.isRemoved(), "Rocket did not disassemble");
        helper.assertTrue(
                ((PortBlockEntity) level.getBlockEntity(cargo))
                                .inventory
                                .getStackInSlot(0)
                                .getCount()
                        == 3,
                "Cargo was lost or duplicated on disassembly");
        helper.assertTrue(
                ((RocketBlockEntity) level.getBlockEntity(origin.above())).tank.getFluidAmount() == 1000,
                "Propellant was lost during disassembly");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void electricRocketKeepsItsCharge(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos origin = helper.absolutePos(new BlockPos(5, 3, 5));
        for (int x = 0; x < 3; x++)
            for (int z = 0; z < 3; z++) level.setBlock(origin.offset(x, -1, z), part("launch_pad"), 2);
        for (int y = 0; y < 10; y++)
            level.setBlock(
                    origin.offset(-1, y, 0), MachinePorts.STRUCTURE_TOWER.get().defaultBlockState(), 2);
        level.setBlock(origin, part("electric_rocket_motor"), 2);
        for (int y = 1; y <= 4; y++) level.setBlock(origin.above(y), part("energy_cell_tank"), 2);
        level.setBlock(origin.above(5), part("guidance_computer"), 2);
        level.setBlock(origin.offset(1, 0, 0), part("seat"), 2);
        RocketBlockEntity cell = (RocketBlockEntity) level.getBlockEntity(origin.above());
        helper.assertTrue(cell.energy.receiveEnergy(300000, false) == 200000, "Energy cell has the wrong capacity");
        BlockPos builderPos = origin.offset(-1, 0, 1);
        level.setBlock(builderPos, part("rocket_builder"), 2);
        RocketBlockEntity builder = (RocketBlockEntity) level.getBlockEntity(builderPos);
        builder.energy.receiveEnergy(12000, false);
        builder.beginAssembly();
        for (int ticks = builder.buildTotal; ticks > 0; ticks--) builder.tick();
        var rockets = level.getEntitiesOfClass(RocketEntity.class, new AABB(origin).inflate(16));
        helper.assertTrue(rockets.size() == 1, "Assembly failed: " + builder.status);
        RocketEntity rocket = rockets.getFirst();
        var energy = rocket.getCapability(Capabilities.Energy.ENTITY, null);
        helper.assertTrue(energy.getAmountAsLong() == 200000, "Assembly lost the charge");
        int charged;
        try (Transaction transaction = Transaction.openRoot()) {
            charged = energy.insert(1000000, transaction);
            transaction.commit();
        }
        helper.assertTrue(charged == 600000, "Rocket did not charge to its capacity");
        CompoundTag saved = EntityTags.saveWithoutId(rocket, level.registryAccess());
        rocket.discard();
        RocketEntity flying = RocketRegistry.ROCKET.get().create(level, EntitySpawnReason.COMMAND);
        EntityTags.load(flying, level.registryAccess(), saved);
        level.addFreshEntity(flying);
        helper.assertTrue(flying.launchFrom(builder), "Electric rocket did not launch");
        flying.tick();
        helper.assertTrue(flying.propellant() < 800000, "Electric rocket used no energy");
        flying.discard();
        RocketEntity restored = RocketRegistry.ROCKET.get().create(level, EntitySpawnReason.COMMAND);
        EntityTags.load(restored, level.registryAccess(), saved);
        level.addFreshEntity(restored);
        restored.disassemble(helper.makeMockPlayer(GameType.SURVIVAL));
        int stored = 0;
        for (int y = 1; y <= 4; y++)
            stored += ((RocketBlockEntity) level.getBlockEntity(origin.above(y))).energy.getEnergyStored();
        helper.assertTrue(stored == 800000, "Disassembly kept " + stored + " FE");
        helper.succeed();
    }

    private static BlockState part(String id) {
        return RocketRegistry.PARTS.get(id).get().defaultBlockState();
    }
}
