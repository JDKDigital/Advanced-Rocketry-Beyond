// SPDX-License-Identifier: MIT
// Copyright (c) 2026 Saymayhem LLC. See NOTICE.md for original source notices.

package advRocketry.orbit;

import advRocketry.multiblock.FormedMachineParts;
import advRocketry.util.MachineChunkLoading;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

public class OrbitalBlock extends Block implements EntityBlock {
    public static final BooleanProperty FORMED = BooleanProperty.create("formed");
    private static final VoxelShape WARP_CONTROLS = Block.box(2, 0, 2, 14, 5, 14);

    public enum Kind {
        BUILDER,
        HATCH,
        TERMINAL,
        MICROWAVE_RECEIVER,
        SOLAR_ARRAY,
        BLACK_HOLE_GENERATOR,
        STATION_GRAVITY_CONTROLLER,
        OBSERVATORY,
        SPACE_ELEVATOR,
        AREA_GRAVITY_CONTROLLER,
        ORBITAL_LASER,
        BIOME_SCANNER,
        BEACON,
        DOCKING_PORT,
        RAILGUN,
        ASTROBODY_PROCESSOR,
        ATMOSPHERE_TERRAFORMER,
        STATION_ALTITUDE_CONTROLLER,
        STATION_ORIENTATION_CONTROLLER,
        FORCE_FIELD_PROJECTOR,
        WARP_CORE,
        WARP_CONTROLLER,
        HOLOGRAPHIC_SELECTOR
    }

    public final Kind kind;

    public OrbitalBlock(Kind kind, Properties properties) {
        super(properties);
        this.kind = kind;
        registerDefaultState(defaultBlockState().setValue(FORMED, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FORMED);
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        if (state.getValue(FORMED)
                && switch (kind) {
                    case SOLAR_ARRAY,
                            BLACK_HOLE_GENERATOR,
                            OBSERVATORY,
                            SPACE_ELEVATOR,
                            AREA_GRAVITY_CONTROLLER,
                            BEACON,
                            RAILGUN,
                            ASTROBODY_PROCESSOR,
                            ATMOSPHERE_TERRAFORMER,
                            WARP_CORE -> true;
                    default -> false;
                }) return RenderShape.INVISIBLE;
        return RenderShape.MODEL;
    }

    @Override
    protected VoxelShape getOcclusionShape(BlockState state) {
        return getRenderShape(state) == RenderShape.INVISIBLE ? Shapes.empty() : super.getOcclusionShape(state);
    }

    @Override
    protected boolean hasAnalogOutputSignal(BlockState state) {
        return kind == Kind.STATION_GRAVITY_CONTROLLER || kind == Kind.STATION_ALTITUDE_CONTROLLER;
    }

    @Override
    protected int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos, Direction direction) {
        return level.getBlockEntity(pos) instanceof OrbitalBlockEntity controller
                ? StationMotionLogic.comparatorSignal(controller)
                : 0;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        if (kind == Kind.WARP_CORE && state.getValue(FORMED)) return WARP_CONTROLS;
        return kind == Kind.HOLOGRAPHIC_SELECTOR
                ? Block.box(0, 0, 0, 16, 8, 16)
                : super.getShape(state, level, pos, context);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new OrbitalBlockEntity(pos, state);
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(
            Level level, BlockState state, BlockEntityType<T> type) {
        if (type != OrbitalRegistry.BLOCK_ENTITY.get()) return null;
        return level.isClientSide()
                ? (world, pos, blockState, entity) -> ((OrbitalBlockEntity) entity).tickClient()
                : (world, pos, blockState, entity) -> ((OrbitalBlockEntity) entity).tick();
    }

    @Override
    protected InteractionResult useWithoutItem(
            BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (player instanceof ServerPlayer serverPlayer
                && level.getBlockEntity(pos) instanceof OrbitalBlockEntity entity) open(entity, serverPlayer);
        return InteractionResult.SUCCESS;
    }

    public static void open(OrbitalBlockEntity entity, ServerPlayer player) {
        player.openMenu(entity, buffer -> OrbitalMenu.writeOpeningData(buffer, entity));
    }

    public static void cleanup(OrbitalBlockEntity entity) {
        FormedMachineParts.remove(entity);
        if (entity.getLevel() instanceof ServerLevel level) MachineChunkLoading.remove(level, entity.getBlockPos());
        OrbitalAssembly.update(entity, false);
        if (entity.blackHoleGenerator()) {
            HorizonSatelliteLogic.unlink(entity);
        }
        if (entity.spaceElevator()) SpaceElevatorLogic.unlink(entity);
        if (entity.beacon()) BeaconLogic.remove(entity);
        if (entity.dockingPort()) DockingPortLogic.remove(entity);
        if (entity.forceFieldProjector()) ForceFieldLogic.remove(entity);
        if (entity.orbitalLaser()) OrbitalLaserLogic.clearLights(entity);
        if (entity.warpCore()) {
            WarpCoreLighting.clear(entity);
            WarpCoreLogic.unregister(entity);
        }
    }
}
