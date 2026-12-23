// SPDX-License-Identifier: MIT
// Copyright (c) 2026 Saymayhem LLC. See NOTICE.md for original source notices.

package advRocketry.rocket;

import advRocketry.AdvancedRocketryConfig;
import advRocketry.DataMaps;
import advRocketry.util.Texts;
import com.mojang.serialization.Codec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.fluids.FluidUtil;

/**
 * Rocket components. Any mod can register its own parts as instances of this block: the kind decides how rocket
 * assembly treats the block, and the block data map for that kind supplies its stats: {@code
 * adv_rocketry:rocket_engine}, {@code adv_rocketry:rocket_tank} or {@code adv_rocketry:rocket_guidance} (see {@link
 * RocketPartStats}). Tank, guidance and builder parts use the {@code adv_rocketry:rocket_component} block entity,
 * which accepts every registered rocket part of those kinds.
 */
public final class RocketPartBlock extends Block implements EntityBlock {
    public enum Kind {
        ENGINE,
        TANK,
        GUIDANCE,
        BUILDER,
        DEPLOYABLE_BUILDER,
        STATION_BUILDER,
        PAD,
        SEAT,
        DRILL,
        CORE
    }

    public enum Fuel implements StringRepresentable {
        MONOPROPELLANT("monopropellant"),
        NUCLEAR("nuclear");

        public static final Codec<Fuel> CODEC = StringRepresentable.fromEnum(Fuel::values);
        private final String name;

        Fuel(String name) {
            this.name = name;
        }

        @Override
        public String getSerializedName() {
            return name;
        }
    }

    public enum TankState implements StringRepresentable {
        TOP("top"),
        BOTTOM("bottom"),
        MIDDLE("middle");
        private final String name;

        TankState(String name) {
            this.name = name;
        }

        @Override
        public String getSerializedName() {
            return name;
        }
    }

    static final double SEAT_HEIGHT = 5.5 / 16;
    private static final VoxelShape SEAT_COLLISION = Block.box(0, 0, 0, 16, SEAT_HEIGHT * 16, 16);
    public static final EnumProperty<TankState> TANK_STATE = EnumProperty.create("tankstates", TankState.class);
    public final Kind kind;

    public RocketPartBlock(Kind kind, Properties properties) {
        super(properties);
        this.kind = kind;
        registerDefaultState(stateDefinition
                .any()
                .setValue(BlockStateProperties.FACING, Direction.DOWN)
                .setValue(TANK_STATE, TankState.MIDDLE));
    }

    /** This part's {@code adv_rocketry:rocket_engine} entry, or {@link RocketPartStats.Engine#NONE} without one. */
    public RocketPartStats.Engine engine() {
        RocketPartStats.Engine entry = builtInRegistryHolder().getData(DataMaps.ROCKET_ENGINE);
        return entry != null ? entry : RocketPartStats.Engine.NONE;
    }

    /** This part's {@code adv_rocketry:rocket_tank} entry, or {@link RocketPartStats.Tank#DEFAULT} without one. */
    public RocketPartStats.Tank tank() {
        RocketPartStats.Tank entry = builtInRegistryHolder().getData(DataMaps.ROCKET_TANK);
        return entry != null ? entry : RocketPartStats.Tank.DEFAULT;
    }

    /**
     * This part's {@code adv_rocketry:rocket_guidance} entry, or {@link RocketPartStats.Guidance#DEFAULT} without one.
     */
    public RocketPartStats.Guidance guidance() {
        RocketPartStats.Guidance entry = builtInRegistryHolder().getData(DataMaps.ROCKET_GUIDANCE);
        return entry != null ? entry : RocketPartStats.Guidance.DEFAULT;
    }

    /** Whether this part keeps an {@code adv_rocketry:rocket_component} block entity. */
    public boolean hasBlockEntity() {
        return kind == Kind.TANK
                || kind == Kind.GUIDANCE
                || kind == Kind.BUILDER
                || kind == Kind.DEPLOYABLE_BUILDER
                || kind == Kind.STATION_BUILDER;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(BlockStateProperties.FACING, TANK_STATE);
    }

    @Override
    protected VoxelShape getCollisionShape(
            BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return kind == Kind.SEAT ? SEAT_COLLISION : super.getCollisionShape(state, level, pos, context);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        Direction facing = kind == Kind.ENGINE
                ? Direction.DOWN
                : context.getHorizontalDirection().getOpposite();
        BlockState state = defaultBlockState().setValue(BlockStateProperties.FACING, facing);
        return kind == Kind.TANK ? tankState(state, context.getLevel(), context.getClickedPos()) : state;
    }

    private BlockState tankState(BlockState state, LevelReader level, BlockPos pos) {
        boolean above = level.getBlockState(pos.above()).is(this),
                below = level.getBlockState(pos.below()).is(this);
        return state.setValue(
                TANK_STATE, above && !below ? TankState.BOTTOM : below && !above ? TankState.TOP : TankState.MIDDLE);
    }

    @Override
    protected BlockState updateShape(
            BlockState state,
            LevelReader level,
            ScheduledTickAccess ticks,
            BlockPos pos,
            Direction direction,
            BlockPos neighborPos,
            BlockState neighbor,
            RandomSource random) {
        return kind == Kind.TANK
                ? tankState(state, level, pos)
                : super.updateShape(state, level, ticks, pos, direction, neighborPos, neighbor, random);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return hasBlockEntity() ? new RocketBlockEntity(pos, state) : null;
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(
            Level level, BlockState state, BlockEntityType<T> type) {
        return !level.isClientSide()
                        && (kind == Kind.BUILDER || kind == Kind.DEPLOYABLE_BUILDER)
                        && type == RocketRegistry.BLOCK_ENTITY.get()
                ? (world, pos, blockState, entity) -> {
                    if (entity instanceof RocketBlockEntity builder) builder.tick();
                }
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
        if (kind == Kind.TANK
                && AdvancedRocketryConfig.canBeFueledByHand()
                && FluidUtil.interactWithFluidHandler(player, hand, level, pos, hit.getDirection()))
            return InteractionResult.SUCCESS;
        if (stack.getItem() instanceof BlockItem) return InteractionResult.PASS;
        return InteractionResult.TRY_WITH_EMPTY_HAND;
    }

    @Override
    protected InteractionResult useWithoutItem(
            BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (kind == Kind.SEAT) {
            if (!level.isClientSide()) {
                var mounts = level.getEntitiesOfClass(SeatEntity.class, new AABB(pos));
                SeatEntity mount = mounts.isEmpty()
                        ? RocketRegistry.SEAT_MOUNT.get().create(level, EntitySpawnReason.TRIGGERED)
                        : mounts.getFirst();
                if (mount != null && mount.getPassengers().isEmpty()) {
                    if (mount.isRemoved() || mounts.isEmpty()) {
                        mount.setPos(pos.getX() + .5, pos.getY() + SEAT_HEIGHT, pos.getZ() + .5);
                        level.addFreshEntity(mount);
                    }
                    player.startRiding(mount);
                }
            }
            return InteractionResult.SUCCESS;
        }
        if (kind == Kind.ENGINE && player.isShiftKeyDown()) {
            if (!level.isClientSide()) {
                Direction current = state.getValue(BlockStateProperties.FACING);
                Direction next = Direction.values()[(current.ordinal() + 1) % Direction.values().length];
                level.setBlock(pos, state.setValue(BlockStateProperties.FACING, next), 3);
                player.sendOverlayMessage(
                        Texts.translate("message.adv_rocketry.rocket_part_block.engine_facing", next.getName()));
            }
            return InteractionResult.SUCCESS;
        }
        if (!(level.getBlockEntity(pos) instanceof RocketBlockEntity entity)) return InteractionResult.PASS;
        if (player instanceof ServerPlayer serverPlayer)
            serverPlayer.openMenu(entity, buffer -> RocketMenu.writeOpeningData(buffer, entity));
        return InteractionResult.SUCCESS;
    }
}
