package advRocketry.processing;

import advRocketry.testing.GameTest;
import advRocketry.testing.GameTestHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.capabilities.Capabilities;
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
}
