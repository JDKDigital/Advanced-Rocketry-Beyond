package advRocketry.processing;

import advRocketry.util.HandlerBridge;
import advRocketry.util.handler.FluidItemHandler;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.transfer.fluid.FluidUtil;

public final class FuelGeneratorBlock extends GeneratorBlock implements EntityBlock {
    public FuelGeneratorBlock(Properties properties) {
        super(properties);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new FuelGeneratorBlockEntity(pos, state);
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(
            Level level, BlockState state, BlockEntityType<T> type) {
        return !level.isClientSide() && type == MachinePorts.FUEL_GENERATOR_ENTITY.get()
                ? (world, pos, current, entity) -> ((FuelGeneratorBlockEntity) entity).tick()
                : null;
    }

    @Override
    protected InteractionResult useItemOn(
            ItemStack stack,
            BlockState state,
            Level level,
            BlockPos pos,
            Player player,
            InteractionHand hand,
            BlockHitResult hit) {
        if (player.isSpectator() || !player.mayBuild()) return InteractionResult.TRY_WITH_EMPTY_HAND;
        if (FluidItemHandler.of(stack) != null) {
            if (!level.isClientSide() && level.getBlockEntity(pos) instanceof FuelGeneratorBlockEntity generator)
                FluidUtil.interactWithFluidHandler(player, hand, pos, HandlerBridge.fluid(generator.tank), null);
            return InteractionResult.SUCCESS;
        }
        return InteractionResult.TRY_WITH_EMPTY_HAND;
    }

    @Override
    protected InteractionResult useWithoutItem(
            BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (player instanceof ServerPlayer server
                && level.getBlockEntity(pos) instanceof FuelGeneratorBlockEntity generator)
            server.openMenu(generator, buffer -> buffer.writeBlockPos(pos));
        return InteractionResult.SUCCESS;
    }

    @Override
    protected boolean hasAnalogOutputSignal(BlockState state) {
        return true;
    }

    @Override
    protected int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos, Direction direction) {
        return level.getBlockEntity(pos) instanceof FuelGeneratorBlockEntity generator
                ? generator.energyStored() * 15 / FuelGeneratorBlockEntity.CAPACITY
                : 0;
    }
}
