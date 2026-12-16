// SPDX-License-Identifier: MIT
// Copyright (c) 2026 Saymayhem LLC. See NOTICE.md for original source notices.

package advRocketry.transport;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.DiodeBlock;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.RedStoneWireBlock;
import net.minecraft.world.level.block.RedstoneTorchBlock;
import net.minecraft.world.level.block.SimpleWaterloggedBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.redstone.Orientation;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

public final class TransportBlock extends Block implements EntityBlock, SimpleWaterloggedBlock {
    public static final BooleanProperty WATERLOGGED = BlockStateProperties.WATERLOGGED;
    public static final BooleanProperty ACTIVE = BooleanProperty.create("active");
    public static final BooleanProperty ENDPOINT = BooleanProperty.create("endpoint");
    public static final BooleanProperty[] SIDES = {
        BooleanProperty.create("down"),
        BooleanProperty.create("up"),
        BooleanProperty.create("north"),
        BooleanProperty.create("south"),
        BooleanProperty.create("west"),
        BooleanProperty.create("east")
    };
    private static final VoxelShape CORE = box(6, 6, 6, 10, 10, 10);
    private static final VoxelShape[] ARMS = {
        box(6, 0, 6, 10, 6, 10),
        box(6, 10, 6, 10, 16, 10),
        box(6, 6, 0, 10, 10, 6),
        box(6, 6, 10, 10, 10, 16),
        box(0, 6, 6, 6, 10, 10),
        box(10, 6, 6, 16, 10, 10)
    };
    public final TransportRegistry.Kind kind;

    public TransportBlock(TransportRegistry.Kind kind, Properties properties) {
        super(properties);
        this.kind = kind;
        BlockState state = stateDefinition
                .any()
                .setValue(ACTIVE, false)
                .setValue(ENDPOINT, false)
                .setValue(WATERLOGGED, false);
        for (var side : SIDES) state = state.setValue(side, false);
        registerDefaultState(state);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(ACTIVE, ENDPOINT, WATERLOGGED);
        builder.add(SIDES);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState()
                .setValue(
                        WATERLOGGED,
                        context.getLevel()
                                        .getFluidState(context.getClickedPos())
                                        .getType()
                                == Fluids.WATER);
    }

    @Override
    protected FluidState getFluidState(BlockState state) {
        return state.getValue(WATERLOGGED) ? Fluids.WATER.getSource(false) : super.getFluidState(state);
    }

    @Override
    protected BlockState updateShape(
            BlockState state,
            LevelReader level,
            ScheduledTickAccess ticks,
            BlockPos pos,
            Direction side,
            BlockPos neighborPos,
            BlockState neighbor,
            RandomSource random) {
        if (state.getValue(WATERLOGGED)) ticks.scheduleTick(pos, Fluids.WATER, Fluids.WATER.getTickDelay(level));
        return super.updateShape(state, level, ticks, pos, side, neighborPos, neighbor, random);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        VoxelShape shape = CORE;
        for (int i = 0; i < 6; i++) if (state.getValue(SIDES[i])) shape = Shapes.or(shape, ARMS[i]);
        return shape;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new TransportBlockEntity(pos, state);
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(
            Level level, BlockState state, BlockEntityType<T> type) {
        return !level.isClientSide() && state.getValue(ENDPOINT) && type == TransportRegistry.ENTITY.get()
                ? (world, pos, current, be) -> TransportNetworks.tick((TransportBlockEntity) be)
                : null;
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState old, boolean moved) {
        super.onPlace(state, level, pos, old, moved);
        if (!state.is(old.getBlock()) && !level.isClientSide()) level.scheduleTick(pos, this, 1);
    }

    @Override
    protected void neighborChanged(
            BlockState state, Level level, BlockPos pos, Block neighbor, Orientation orientation, boolean moved) {
        if (!level.isClientSide()) {
            if (level.getBlockEntity(pos) instanceof TransportBlockEntity pipe) {
                if (neighbor instanceof ButtonBlock
                        || neighbor instanceof LeverBlock
                        || neighbor instanceof DiodeBlock
                        || neighbor instanceof RedStoneWireBlock
                        || neighbor instanceof RedstoneTorchBlock
                        || neighbor == Blocks.REDSTONE_BLOCK) {
                    TransportNetworks.routesChanged(pipe, false);
                    return;
                }
                pipe.wake();
                pipe.connectionsDirty = true;
            }
            TransportNetworks.invalidate(level, pos);
            level.scheduleTick(pos, this, 1);
        }
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (level.getBlockEntity(pos) instanceof TransportBlockEntity pipe) {
            if (pipe.connectionsDirty) pipe.refreshConnections();
            if (pipe.sensorUntil != 0 && pipe.sensorUntil <= level.getGameTime()) {
                pipe.sensorUntil = 0;
                level.updateNeighborsAt(pos, this);
            }
            if (pipe.activeUntil <= level.getGameTime()
                    && level.getBlockState(pos).getValue(ACTIVE))
                level.setBlock(
                        pos,
                        level.getBlockState(pos).setValue(ACTIVE, false),
                        Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
            else if (pipe.activeUntil > level.getGameTime())
                level.scheduleTick(pos, this, (int) (pipe.activeUntil - level.getGameTime()));
        }
    }

    @Override
    protected boolean isSignalSource(BlockState state) {
        return true;
    }

    @Override
    protected int getSignal(BlockState state, BlockGetter level, BlockPos pos, Direction direction) {
        return level.getBlockEntity(pos) instanceof TransportBlockEntity pipe
                        && pipe.getLevel() != null
                        && pipe.sensorUntil > pipe.getLevel().getGameTime()
                ? 15
                : 0;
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
        return stack.getItem() instanceof BlockItem ? InteractionResult.PASS : InteractionResult.TRY_WITH_EMPTY_HAND;
    }

    @Override
    protected InteractionResult useWithoutItem(
            BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (player instanceof ServerPlayer server && level.getBlockEntity(pos) instanceof TransportBlockEntity pipe)
            server.openMenu(pipe, buf -> {
                buf.writeBlockPos(pos);
                buf.writeEnum(kind);
            });
        return InteractionResult.SUCCESS;
    }

    @Override
    protected void affectNeighborsAfterRemoval(BlockState state, ServerLevel level, BlockPos pos, boolean moved) {
        TransportNetworks.invalidate(level, pos);
        super.affectNeighborsAfterRemoval(state, level, pos, moved);
    }
}
