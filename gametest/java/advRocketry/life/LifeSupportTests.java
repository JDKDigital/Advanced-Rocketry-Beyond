package advRocketry.life;

import advRocketry.processing.ProcessingFluids;
import advRocketry.processing.ProcessingRegistry;
import advRocketry.testing.GameTest;
import advRocketry.testing.GameTestHolder;
import advRocketry.transport.TransportRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

@GameTestHolder("adv_rocketry")
public final class LifeSupportTests {

    @GameTest(template = "empty")
    public static void oxygenRoomRejectsLeaks(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos start = helper.absolutePos(new BlockPos(5, 3, 5));
        for (int x = 0; x < 5; x++)
            for (int y = 0; y < 5; y++)
                for (int z = 0; z < 5; z++)
                    level.setBlock(
                            start.offset(x, y, z),
                            x == 0 || x == 4 || y == 0 || y == 4 || z == 0 || z == 4
                                    ? Blocks.GLASS.defaultBlockState()
                                    : Blocks.AIR.defaultBlockState(),
                            2);
        var sealed = SealedRooms.scan(level, start.offset(2, 2, 2));
        helper.assertTrue(sealed.size() == 27, "Sealed room volume is incorrect: " + sealed.size());
        BlockPos door = start.offset(4, 1, 2);
        level.setBlock(door, LifeSupportRegistry.AIRLOCK.get().defaultBlockState(), 2);
        level.setBlock(
                door.above(),
                LifeSupportRegistry.AIRLOCK
                        .get()
                        .defaultBlockState()
                        .setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.UPPER),
                2);
        helper.assertTrue(
                SealedRooms.scan(level, start.offset(2, 2, 2)).size() == 27, "Closed airlock did not seal the room");
        level.setBlock(door, level.getBlockState(door).setValue(BlockStateProperties.OPEN, true), 2);
        level.setBlock(door.above(), level.getBlockState(door.above()).setValue(BlockStateProperties.OPEN, true), 2);
        helper.assertTrue(
                SealedRooms.scan(level, start.offset(2, 2, 2)).isEmpty(), "Open airlock did not expose the room");
        level.setBlock(door, level.getBlockState(door).setValue(BlockStateProperties.OPEN, false), 2);
        level.setBlock(door.above(), level.getBlockState(door.above()).setValue(BlockStateProperties.OPEN, false), 2);
        BlockPos pipeGap = start.offset(0, 2, 2);
        level.setBlock(pipeGap, Blocks.AIR.defaultBlockState(), 2);
        helper.assertTrue(SealedRooms.scan(level, start.offset(2, 2, 2)).isEmpty(), "Open pipe frame did not leak");
        for (BlockPos frame : new BlockPos[] {pipeGap.above(), pipeGap.below(), pipeGap.north(), pipeGap.south()})
            level.setBlock(frame, LifeSupportRegistry.PIPE_SEALER.get().defaultBlockState(), 2);
        helper.assertTrue(
                SealedRooms.scan(level, start.offset(2, 2, 2)).size() == 27,
                "Original four-piece pipe sealer frame did not close the gap");
        for (var kind : TransportRegistry.Kind.values()) {
            level.setBlock(pipeGap, TransportRegistry.ALL.get(kind).get().defaultBlockState(), 2);
            helper.assertTrue(
                    SealedRooms.scan(level, start.offset(2, 2, 2)).size() == 27,
                    "Pipe sealer frame must keep the room airtight around " + kind);
        }
        level.setBlock(pipeGap.above(), Blocks.GLASS.defaultBlockState(), 2);
        helper.assertTrue(
                SealedRooms.scan(level, start.offset(2, 2, 2)).isEmpty(), "Broken pipe sealer frame stayed airtight");
        level.setBlock(pipeGap, Blocks.GLASS.defaultBlockState(), 2);
        BlockPos ventPos = start.offset(0, 2, 2);
        level.setBlock(ventPos, LifeSupportRegistry.VENT.get().defaultBlockState(), 2);
        var vent = (OxygenBlockEntity) level.getBlockEntity(ventPos);
        vent.setRoom(sealed);
        vent.energy.receiveEnergy(1000, false);
        vent.tank.fill(
                new FluidStack(ProcessingFluids.DEFINITIONS.get("oxygen").source.get(), 1000),
                IFluidHandler.FluidAction.EXECUTE);
        vent.tick();
        helper.assertTrue(
                vent.active && SealedRooms.breathable(level, start.offset(2, 2, 2)),
                "Powered oxygen vent did not pressurize the room");
        helper.assertTrue(
                vent.getUpdatePacket() != null
                        && vent.getUpdateTag(level.registryAccess()).getBooleanOr("active", false),
                "Vent activity was not synchronized for client effects");
        BlockPos firstScrubber = ventPos.west();
        BlockPos secondScrubber = ventPos.north();
        level.setBlock(firstScrubber, LifeSupportRegistry.CARBON_SCRUBBER.get().defaultBlockState(), 2);
        level.setBlock(secondScrubber, LifeSupportRegistry.CARBON_SCRUBBER.get().defaultBlockState(), 2);
        var first = (CarbonScrubberBlockEntity) level.getBlockEntity(firstScrubber);
        var second = (CarbonScrubberBlockEntity) level.getBlockEntity(secondScrubber);
        first.cartridge.setStackInSlot(
                0,
                new ItemStack(ProcessingRegistry.PART_ITEMS
                        .get("carbon_scrubber_cartridge")
                        .get()));
        second.cartridge.setStackInSlot(
                0,
                new ItemStack(ProcessingRegistry.PART_ITEMS
                        .get("carbon_scrubber_cartridge")
                        .get()));
        helper.assertTrue(
                first.comparatorOutput() == 15 && first.useCharge(),
                "Original scrubber cartridge did not expose charge or accept wear");
        int oxygenBefore = vent.tank.getFluidAmount();
        int energyBefore = vent.energy.getEnergyStored();
        vent.tick();
        helper.assertTrue(
                vent.active
                        && vent.tank.getFluidAmount() == oxygenBefore
                        && vent.energy.getEnergyStored() == energyBefore - 21,
                "Two scrubbers did not exchange extra power for zero oxygen consumption");
        level.setBlock(start.offset(4, 2, 2), Blocks.AIR.defaultBlockState(), 2);
        helper.assertTrue(SealedRooms.scan(level, start.offset(2, 2, 2)).isEmpty(), "A leaking room remained sealed");
        vent.energy.setEnergy(0);
        vent.tick();
        helper.assertTrue(
                !vent.active && !vent.getUpdateTag(level.registryAccess()).getBooleanOr("active", false),
                "An unpowered vent continued supplying oxygen or its client effect");
        helper.succeed();
    }
}
