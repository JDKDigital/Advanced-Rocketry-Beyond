package advRocketry.processing;

import advRocketry.orbit.FluidTankBlockEntity;
import advRocketry.orbit.OrbitalRegistry;
import advRocketry.orbit.PumpBlockEntity;
import advRocketry.testing.GameTest;
import advRocketry.testing.GameTestHolder;
import advRocketry.util.TagIo;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;

@GameTestHolder("adv_rocketry")
public final class TransferRollbackTests {
    private static int count(PortBlockEntity port) {
        int total = 0;
        for (int slot = 0; slot < port.inventory.getSlots(); slot++)
            total += port.inventory.getStackInSlot(slot).getCount();
        return total;
    }

    @GameTest(template = "empty")
    public static void abortedItemTransfersLeaveHatchesUnchanged(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos inputPos = helper.absolutePos(new BlockPos(3, 3, 3));
        BlockPos outputPos = inputPos.south(2);
        BlockPos containerPos = inputPos.south(4);
        level.setBlock(inputPos, MachinePorts.BLOCK_ITEM_INPUT_BLOCK.get().defaultBlockState(), 3);
        level.setBlock(outputPos, MachinePorts.BLOCK_ITEM_OUTPUT_BLOCK.get().defaultBlockState(), 3);
        level.setBlock(containerPos, MachinePorts.BLOCK_FLUID_INPUT_BLOCK.get().defaultBlockState(), 3);
        var input = (PortBlockEntity) level.getBlockEntity(inputPos);
        var output = (PortBlockEntity) level.getBlockEntity(outputPos);
        var container = (PortBlockEntity) level.getBlockEntity(containerPos);
        var inputItems = level.getCapability(Capabilities.Item.BLOCK, inputPos, Direction.UP);
        var outputItems = level.getCapability(Capabilities.Item.BLOCK, outputPos, Direction.UP);
        var containerItems = level.getCapability(Capabilities.Item.BLOCK, containerPos, Direction.UP);
        helper.assertTrue(
                inputItems != null && outputItems != null && containerItems != null, "Hatch lost its item capability");
        var iron = ItemResource.of(Items.IRON_INGOT);
        try (var transaction = Transaction.openRoot()) {
            helper.assertTrue(inputItems.insert(iron, 64, transaction) == 64, "Input hatch refused a test insert");
        }
        helper.assertTrue(count(input) == 0, "Aborted insert left items in the input hatch");
        output.inventory.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 16));
        try (var transaction = Transaction.openRoot()) {
            helper.assertTrue(outputItems.extract(iron, 16, transaction) == 16, "Output hatch refused a test extract");
        }
        helper.assertTrue(count(output) == 16, "Aborted extract removed items from the output hatch");
        try (var transaction = Transaction.openRoot()) {
            helper.assertTrue(
                    containerItems.insert(0, ItemResource.of(Items.WATER_BUCKET), 1, transaction) == 1,
                    "Fluid hatch refused a test bucket");
        }
        helper.assertTrue(count(container) == 0, "Aborted insert left a bucket in the fluid hatch");
        try (var transaction = Transaction.openRoot()) {
            try (var nested = Transaction.open(transaction)) {
                inputItems.insert(iron, 8, nested);
            }
            helper.assertTrue(inputItems.insert(iron, 4, transaction) == 4, "Input hatch refused a nested insert");
            transaction.commit();
        }
        helper.assertTrue(count(input) == 4, "Committed insert after an aborted nested one stored the wrong amount");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void abortedFluidTransfersLeaveTanksUnchanged(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos inputPos = helper.absolutePos(new BlockPos(3, 3, 3));
        BlockPos outputPos = inputPos.south(2);
        BlockPos pumpPos = inputPos.south(4);
        BlockPos lowerPos = inputPos.east(3);
        level.setBlock(inputPos, MachinePorts.BLOCK_FLUID_INPUT_BLOCK.get().defaultBlockState(), 3);
        level.setBlock(outputPos, MachinePorts.BLOCK_FLUID_OUTPUT_BLOCK.get().defaultBlockState(), 3);
        level.setBlock(pumpPos, OrbitalRegistry.PUMP.get().defaultBlockState(), 3);
        level.setBlock(lowerPos, OrbitalRegistry.FLUID_TANK.get().defaultBlockState(), 3);
        level.setBlock(lowerPos.above(), OrbitalRegistry.FLUID_TANK.get().defaultBlockState(), 3);
        var input = (PortBlockEntity) level.getBlockEntity(inputPos);
        var output = (PortBlockEntity) level.getBlockEntity(outputPos);
        var pump = (PumpBlockEntity) level.getBlockEntity(pumpPos);
        var lower = (FluidTankBlockEntity) level.getBlockEntity(lowerPos);
        var upper = (FluidTankBlockEntity) level.getBlockEntity(lowerPos.above());
        var inputFluid = level.getCapability(Capabilities.Fluid.BLOCK, inputPos, Direction.UP);
        var outputFluid = level.getCapability(Capabilities.Fluid.BLOCK, outputPos, Direction.UP);
        var pumpFluid = level.getCapability(Capabilities.Fluid.BLOCK, pumpPos, Direction.UP);
        var columnFluid = level.getCapability(Capabilities.Fluid.BLOCK, lowerPos, Direction.UP);
        helper.assertTrue(
                inputFluid != null && outputFluid != null && pumpFluid != null && columnFluid != null,
                "Block lost its fluid capability");
        var water = FluidResource.of(Fluids.WATER);
        try (var transaction = Transaction.openRoot()) {
            helper.assertTrue(inputFluid.insert(water, 1000, transaction) == 1000, "Input hatch refused a test fill");
        }
        helper.assertTrue(input.myTank.isEmpty(), "Aborted fill left fluid in the input hatch");
        output.myTank.fill(new FluidStack(Fluids.WATER, 2000), IFluidHandler.FluidAction.EXECUTE);
        try (var transaction = Transaction.openRoot()) {
            helper.assertTrue(
                    outputFluid.extract(water, 1000, transaction) == 1000, "Output hatch refused a test drain");
        }
        helper.assertTrue(output.myTank.getFluidAmount() == 2000, "Aborted drain removed fluid from the output hatch");
        pump.tank.fill(new FluidStack(Fluids.WATER, 3000), IFluidHandler.FluidAction.EXECUTE);
        try (var transaction = Transaction.openRoot()) {
            helper.assertTrue(pumpFluid.extract(water, 3000, transaction) == 3000, "Pump refused a test drain");
        }
        helper.assertTrue(pump.tank.getFluidAmount() == 3000, "Aborted drain emptied the pump");
        int capacity = lower.tank.getCapacity();
        try (var transaction = Transaction.openRoot()) {
            helper.assertTrue(
                    columnFluid.insert(water, capacity + 500, transaction) == capacity + 500,
                    "Tank column refused a test fill");
            helper.assertTrue(upper.tank.getFluidAmount() == 500, "Test fill did not reach the upper tank");
        }
        helper.assertTrue(lower.tank.isEmpty() && upper.tank.isEmpty(), "Aborted fill left fluid in the tank column");
        try (var transaction = Transaction.openRoot()) {
            columnFluid.insert(water, capacity + 500, transaction);
            transaction.commit();
        }
        try (var transaction = Transaction.openRoot()) {
            helper.assertTrue(columnFluid.extract(water, 1000, transaction) == 1000, "Tank column refused a drain");
        }
        helper.assertTrue(
                lower.tank.getFluidAmount() == capacity && upper.tank.getFluidAmount() == 500,
                "Aborted drain changed the tank column");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void abortedEnergyTransfersLeaveBuffersUnchanged(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos coalPos = helper.absolutePos(new BlockPos(3, 3, 3));
        BlockPos fuelPos = coalPos.south(2);
        BlockPos inputPos = coalPos.south(4);
        level.setBlock(coalPos, MachinePorts.COAL_GENERATOR.get().defaultBlockState(), 3);
        level.setBlock(fuelPos, MachinePorts.FUEL_GENERATOR.get().defaultBlockState(), 3);
        level.setBlock(inputPos, MachinePorts.BLOCK_ENERGY_INPUT_BLOCK.get().defaultBlockState(), 3);
        var coal = (CoalGeneratorBlockEntity) level.getBlockEntity(coalPos);
        var fuel = (FuelGeneratorBlockEntity) level.getBlockEntity(fuelPos);
        var input = (PortBlockEntity) level.getBlockEntity(inputPos);
        var tag = new CompoundTag();
        tag.putInt("energy", 5000);
        TagIo.load(coal, tag, level.registryAccess());
        TagIo.load(fuel, tag, level.registryAccess());
        helper.assertTrue(
                coal.output.getEnergyStored() == 5000 && fuel.output.getEnergyStored() == 5000,
                "Generators did not load their test charge");
        for (BlockPos pos : new BlockPos[] {coalPos, fuelPos}) {
            var energy = level.getCapability(Capabilities.Energy.BLOCK, pos, Direction.UP);
            helper.assertTrue(energy != null, "Generator lost its energy capability");
            try (var transaction = Transaction.openRoot()) {
                helper.assertTrue(energy.extract(1000, transaction) == 1000, "Generator refused a test extract");
            }
            helper.assertTrue(energy.getAmountAsInt() == 5000, "Aborted extract drained the generator");
            try (var transaction = Transaction.openRoot()) {
                energy.extract(1000, transaction);
                transaction.commit();
            }
            helper.assertTrue(energy.getAmountAsInt() == 4000, "Committed extract did not drain the generator");
        }
        var plug = level.getCapability(Capabilities.Energy.BLOCK, inputPos, Direction.UP);
        helper.assertTrue(plug != null, "Power input lost its energy capability");
        try (var transaction = Transaction.openRoot()) {
            helper.assertTrue(plug.insert(1000, transaction) == 1000, "Power input refused a test insert");
        }
        helper.assertTrue(input.energyStorage.getEnergyStored() == 0, "Aborted insert charged the power input");
        helper.succeed();
    }
}
