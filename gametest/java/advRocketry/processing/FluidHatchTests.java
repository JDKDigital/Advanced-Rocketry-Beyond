package advRocketry.processing;

import advRocketry.testing.GameTest;
import advRocketry.testing.GameTestHolder;
import io.netty.buffer.Unpooled;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.level.GameType;

@GameTestHolder("adv_rocketry")
public final class FluidHatchTests {

    @GameTest(template = "empty")
    public static void menuOpeningCarriesPortsBeforeBlockEntitiesArrive(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos input = helper.absolutePos(new BlockPos(3, 3, 3));
        BlockPos output = input.east(2);
        level.setBlock(input, MachinePorts.BLOCK_FLUID_INPUT_BLOCK.get().defaultBlockState(), 3);
        level.setBlock(output, MachinePorts.BLOCK_FLUID_OUTPUT_BLOCK.get().defaultBlockState(), 3);
        RegistryFriendlyByteBuf buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), level.registryAccess());
        try {
            MachineMenu.writeOpeningData(buffer, input, List.of(input, output), level);
            level.removeBlockEntity(input);
            level.removeBlockEntity(output);
            var menu =
                    new MachineMenu(0, helper.makeMockPlayer(GameType.SURVIVAL).getInventory(), buffer);
            helper.assertTrue(
                    menu.ports().size() == 2 && menu.slots.size() == 40,
                    "Opening packet lost unloaded port definitions or container slots");
            helper.assertTrue(
                    menu.ports().getFirst().kind() == MachinePorts.Kind.FLUID_INPUT
                            && menu.ports().getLast().kind() == MachinePorts.Kind.FLUID_OUTPUT,
                    "Opening packet changed port roles");
            for (int index = 0; index < 9; index++) menu.setData(index, 0);
            helper.succeed();
        } finally {
            buffer.release();
        }
    }
}
