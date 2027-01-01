// SPDX-License-Identifier: MIT
// Copyright (c) 2026 Saymayhem LLC. See NOTICE.md for original source notices.

package advRocketry.processing;

import advRocketry.util.Texts;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;
import org.jspecify.annotations.Nullable;

public final class ProcessingBlock extends Block implements EntityBlock {
    public static final BooleanProperty FORMED = BooleanProperty.create("state");
    private final @Nullable MachineType builtIn;
    private final @Nullable Supplier<SoundEvent> sound;
    private final boolean hidesParts;

    public ProcessingBlock(MachineType machine, Properties properties) {
        this(machine, ProcessingRegistry.MACHINE_SOUNDS.get(machine), true, properties);
    }

    public ProcessingBlock(@Nullable Supplier<SoundEvent> sound, boolean hidesParts, Properties properties) {
        this(null, sound, hidesParts, properties);
    }

    private ProcessingBlock(
            @Nullable MachineType builtIn,
            @Nullable Supplier<SoundEvent> sound,
            boolean hidesParts,
            Properties properties) {
        super(properties);
        this.builtIn = builtIn;
        this.sound = sound;
        this.hidesParts = hidesParts;
        registerDefaultState(stateDefinition
                .any()
                .setValue(FORMED, false)
                .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH));
    }

    public Identifier machine() {
        return BuiltInRegistries.BLOCK.getKey(this);
    }

    public @Nullable MachineType builtIn() {
        return builtIn;
    }

    public @Nullable Supplier<SoundEvent> sound() {
        return sound;
    }

    public boolean hidesParts() {
        return hidesParts;
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return builtIn == MachineType.ELECTRIC_ARC_FURNACE && state.getValue(FORMED)
                ? RenderShape.INVISIBLE
                : RenderShape.MODEL;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FORMED, BlockStateProperties.HORIZONTAL_FACING);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState()
                .setValue(
                        BlockStateProperties.HORIZONTAL_FACING,
                        context.getHorizontalDirection().getOpposite());
    }

    @Override
    protected InteractionResult useWithoutItem(
            BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (player instanceof ServerPlayer serverPlayer
                && level.getBlockEntity(pos) instanceof ProcessingBlockEntity machine) open(machine, serverPlayer);
        return InteractionResult.SUCCESS;
    }

    public static void open(ProcessingBlockEntity machine, ServerPlayer player) {
        if (machine.scanStructure())
            player.openMenu(
                    machine,
                    buffer -> MachineMenu.writeOpeningData(
                            buffer, machine.getBlockPos(), machine.menuPorts(), machine.getLevel()));
        else
            player.sendOverlayMessage(Texts.translate(
                    "message.adv_rocketry.processing_block.incomplete",
                    machine.getBlockState().getBlock().getName()));
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new ProcessingBlockEntity(pos, state);
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(
            Level level, BlockState state, BlockEntityType<T> type) {
        return type == ProcessingRegistry.BLOCK_ENTITY.get()
                ? (world, pos, blockState, entity) -> ((ProcessingBlockEntity) entity).tick()
                : null;
    }
}
