package advRocketry.rocket;

import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.neoforged.neoforge.items.IItemHandler;

public abstract class RocketInfrastructureBlock extends Block implements EntityBlock {
    public static final EnumProperty<Direction> FACING = BlockStateProperties.HORIZONTAL_FACING;
    public static final BooleanProperty POWERED = BlockStateProperties.POWERED;
    private final Supplier<? extends BlockEntityType<?>> type;

    protected RocketInfrastructureBlock(Properties properties, Supplier<? extends BlockEntityType<?>> type) {
        super(properties);
        this.type = type;
        BlockState state = defaultBlockState().setValue(FACING, Direction.NORTH);
        registerDefaultState(state.hasProperty(POWERED) ? state.setValue(POWERED, false) : state);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState()
                .setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(
            Level level, BlockState state, BlockEntityType<T> type) {
        return !level.isClientSide() && type == this.type.get()
                ? (world, pos, blockState, entity) -> ((RocketInfrastructure) entity).tick()
                : null;
    }

    protected IItemHandler contents(BlockEntity entity) {
        return null;
    }

    static void dropContents(BlockEntity entity, BlockPos pos, BlockState state) {
        if (entity.getLevel() == null || !(state.getBlock() instanceof RocketInfrastructureBlock block)) return;
        IItemHandler contents = block.contents(entity);
        if (contents != null)
            for (int slot = 0; slot < contents.getSlots(); slot++)
                popResource(entity.getLevel(), pos, contents.extractItem(slot, 64, false));
    }
}
