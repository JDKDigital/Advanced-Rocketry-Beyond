package advRocketry.rocket;

import advRocketry.ModComponents;
import advRocketry.orbit.OrbitalBlockEntity;
import advRocketry.orbit.OrbitalRegistry;
import advRocketry.orbit.SatelliteItem;
import advRocketry.orbit.SatelliteProperties;
import advRocketry.orbit.SatelliteType;
import advRocketry.processing.MachinePorts;
import advRocketry.processing.PortBlockEntity;
import advRocketry.processing.ProcessingFluids;
import advRocketry.processing.ProcessingRegistry;
import advRocketry.testing.EntityTags;
import advRocketry.testing.GameTest;
import advRocketry.testing.GameTestHolder;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

@GameTestHolder("rocket_disassembly_audit")
public final class RocketDisassemblyCancellationTests {
    @GameTest(template = "empty")
    public static void placementDenialPreservesRocketAndAllowsRetry(GameTestHelper helper) {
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
        var cargoInventory = ((PortBlockEntity) level.getBlockEntity(cargo)).inventory;
        var payload = new ItemStack(OrbitalRegistry.SATELLITE.get());
        var modules = SatelliteItem.modules(payload);
        for (var item : BuiltInRegistries.ITEM) {
            var stack = new ItemStack(item);
            if (!stack.isEmpty() && modules.isItemValid(1, stack)) {
                modules.setStackInSlot(1, stack);
                break;
            }
        }
        helper.assertTrue(!modules.getStackInSlot(1).isEmpty(), "Missing valid satellite module fixture");
        payload.set(DataComponents.CUSTOM_NAME, Component.literal("Audit payload"));
        cargoInventory.setStackInSlot(1, payload.copy());
        var chip = new ItemStack(OrbitalRegistry.PLANET_CHIP.get());
        chip.set(DataComponents.CUSTOM_NAME, Component.literal("Audit guidance"));
        ((RocketBlockEntity) level.getBlockEntity(origin.offset(0, 7, 0)))
                .guidanceInventory.setStackInSlot(0, chip.copy());
        var satellite = payload.copy();
        satellite.set(ModComponents.SATELLITE, new SatelliteProperties(123, SatelliteType.SOLAR_ENERGY, 10, 100, 0));
        var hatchPos = origin.offset(1, 2, 0);
        level.setBlock(hatchPos, OrbitalRegistry.HATCH.get().defaultBlockState(), 2);
        ((OrbitalBlockEntity) level.getBlockEntity(hatchPos)).inventory.setStackInSlot(0, satellite.copy());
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
        helper.assertTrue(
                level.getEntitiesOfClass(ItemEntity.class, new AABB(origin).inflate(16))
                        .isEmpty(),
                "Assembly spilled duplicated inventory items");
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
                        && restored.structure().cells.size() == 12
                        && restored.structure().intakePower == 10,
                "Rocket state changed on reload");
        for (int i = 0; i < 5; i++) restored.missionCargo.add(new ItemStack(Items.EMERALD, 60));
        level.setBlock(cargo, Blocks.STONE.defaultBlockState(), 2);
        restored.disassemble(null);
        helper.assertTrue(
                !restored.isRemoved()
                        && restored.missionCargo.stream()
                                        .mapToInt(ItemStack::getCount)
                                        .sum()
                                == 300,
                "Obstructed disassembly mutated rocket cargo");
        helper.assertTrue(level.isEmptyBlock(origin), "Obstructed disassembly partially restored ship");
        level.setBlock(cargo, Blocks.AIR.defaultBlockState(), 2);
        var survival = helper.makeMockPlayer(GameType.SURVIVAL);
        var beforeDenial = EntityTags.saveWithoutId(restored, restored.level().registryAccess());
        for (boolean automated : new boolean[] {false, true})
            for (int deniedIndex : new int[] {0, restored.structure.cells.size() - 1}) {
                var actor = automated ? restored : survival;
                var deniedPos = restored.origin()
                        .offset(restored.structure.cells.get(deniedIndex).position());
                int[] visited = {0};
                Consumer<BlockEvent.EntityPlaceEvent> deny = event -> {
                    if (event.getLevel() == level && event.getEntity() == actor) {
                        var expected = restored.structure.cells.stream()
                                .filter(cell -> restored.origin()
                                        .offset(cell.position())
                                        .equals(event.getPos()))
                                .findFirst()
                                .orElseThrow()
                                .state();
                        helper.assertTrue(
                                event.getPlacedBlock().equals(expected)
                                        && event.getState().equals(expected),
                                "Protection event reports destination air instead of the rocket block");
                        helper.assertTrue(
                                event.getBlockSnapshot().getState().isAir() && level.isEmptyBlock(event.getPos()),
                                "Preflight mutated destination or lost original snapshot");
                        visited[0]++;
                        if (event.getPos().equals(deniedPos)) event.setCanceled(true);
                    }
                };
                NeoForge.EVENT_BUS.addListener(deny);
                try {
                    restored.disassemble(automated ? null : survival);
                } finally {
                    NeoForge.EVENT_BUS.unregister(deny);
                }
                helper.assertTrue(
                        visited[0] == deniedIndex + 1, "Placement denial did not exercise expected event order");
                helper.assertTrue(!restored.isRemoved(), "Denied disassembly removed rocket");
                helper.assertTrue(
                        beforeDenial.equals(EntityTags.saveWithoutId(
                                restored, restored.level().registryAccess())),
                        "Denied disassembly changed rocket NBT");
                for (var cell : restored.structure.cells)
                    helper.assertTrue(
                            level.isEmptyBlock(restored.origin().offset(cell.position())),
                            "Denied disassembly partially placed blocks");
                helper.assertTrue(
                        level.getEntitiesOfClass(ItemEntity.class, new AABB(origin).inflate(16))
                                .isEmpty(),
                        "Denied disassembly spilled cargo");
            }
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
        helper.assertTrue(
                ItemStack.matches(
                        satellite, ((OrbitalBlockEntity) level.getBlockEntity(hatchPos)).inventory.getStackInSlot(0)),
                "Satellite hatch payload components lost");
        var returned = ((PortBlockEntity) level.getBlockEntity(cargo)).inventory;
        helper.assertTrue(ItemStack.matches(payload, returned.getStackInSlot(1)), "Payload components lost");
        helper.assertTrue(
                ItemStack.matches(
                        chip,
                        ((RocketBlockEntity) level.getBlockEntity(origin.offset(0, 7, 0)))
                                .guidanceInventory.getStackInSlot(0)),
                "Guidance chip components lost");
        int emeralds = 0;
        for (int slot = 0; slot < returned.getSlots(); slot++)
            if (returned.getStackInSlot(slot).is(Items.EMERALD))
                emeralds += returned.getStackInSlot(slot).getCount();
        for (var drop : level.getEntitiesOfClass(ItemEntity.class, new AABB(origin).inflate(16)))
            if (drop.getItem().is(Items.EMERALD)) emeralds += drop.getItem().getCount();
        helper.assertTrue(emeralds == 300, "Mission cargo overflow lost or duplicated: " + emeralds);
        for (var cell : restored.structure.cells) {
            var pos = restored.origin().offset(cell.position());
            level.removeBlockEntity(pos);
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
        }
        restored.disassemble(null);
        helper.assertTrue(level.isEmptyBlock(cargo), "Removed rocket disassembled a second time");
        helper.succeed();
    }
}
