// SPDX-License-Identifier: MIT
// Copyright (c) 2026 Saymayhem LLC. See NOTICE.md for original source notices.

package advRocketry.life;

import advRocketry.AdvancedRocketryConfig;
import advRocketry.Main;
import advRocketry.ModTags;
import advRocketry.processing.MachinePorts;
import advRocketry.space.GalaxyData;
import it.unimi.dsi.fastutil.longs.LongIterator;
import it.unimi.dsi.fastutil.longs.LongSet;
import java.util.ArrayDeque;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.StandingAndWallBlockItem;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.TorchBlock;
import net.minecraft.world.level.block.WallTorchBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.event.level.BlockDropsEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Original combustion-independent thermite light and station lamp. */
public final class LightingRegistry {
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(Main.MODID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(Main.MODID);

    public static final Supplier<Block> CIRCLE_LIGHT = BLOCKS.registerBlock(
            "circle_light", Block::new, props -> props.strength(2).lightLevel(state -> 15));
    public static final Supplier<TorchBlock> THERMITE_TORCH = BLOCKS.registerBlock(
            "thermite_torch",
            props -> new TorchBlock(ParticleTypes.FLAME, props),
            props -> props.noCollision().instabreak().lightLevel(state -> 15));
    public static final Supplier<WallTorchBlock> THERMITE_WALL_TORCH = BLOCKS.registerBlock(
            "thermite_wall_torch",
            props -> new WallTorchBlock(ParticleTypes.FLAME, props),
            props -> props.noCollision().instabreak().lightLevel(state -> 15));
    public static final Supplier<ExtinguishedTorchBlock> UNLIT_TORCH = BLOCKS.registerBlock(
            "unlit_torch",
            ExtinguishedTorchBlock::new,
            props -> props.noCollision().instabreak());
    public static final Supplier<ExtinguishedWallTorchBlock> UNLIT_WALL_TORCH = BLOCKS.registerBlock(
            "unlit_wall_torch",
            ExtinguishedWallTorchBlock::new,
            props -> props.noCollision().instabreak());
    public static final Supplier<Item> UNLIT_TORCH_ITEM = ITEMS.registerItem(
            "unlit_torch",
            props -> new StandingAndWallBlockItem(UNLIT_TORCH.get(), UNLIT_WALL_TORCH.get(), Direction.DOWN, props),
            props -> props.useBlockDescriptionPrefix());

    static {
        ITEMS.registerSimpleBlockItem("circle_light", CIRCLE_LIGHT);
        ITEMS.registerItem(
                "thermite_torch",
                props -> new StandingAndWallBlockItem(
                        THERMITE_TORCH.get(), THERMITE_WALL_TORCH.get(), Direction.DOWN, props),
                props -> props.useBlockDescriptionPrefix());
    }

    private record AirLoss(LongIterator cells, LongSet remaining) {}

    private static final Map<ServerLevel, ArrayDeque<AirLoss>> AIR_LOSS = new WeakHashMap<>();

    private LightingRegistry() {}

    public static void register(IEventBus bus) {
        BLOCKS.register(bus);
        ITEMS.register(bus);
        bus.addListener(LightingRegistry::creative);
        NeoForge.EVENT_BUS.addListener(LightingRegistry::advanceAirLoss);
        NeoForge.EVENT_BUS.addListener(LevelEvent.Unload.class, event -> AIR_LOSS.remove(event.getLevel()));
        NeoForge.EVENT_BUS.addListener(LightingRegistry::placed);
        NeoForge.EVENT_BUS.addListener(LightingRegistry::drops);
    }

    private static void creative(BuildCreativeModeTabContentsEvent event) {
        if (event.getTab() == MachinePorts.TAB.get()) {
            event.accept(CIRCLE_LIGHT.get());
            event.accept(THERMITE_TORCH.get());
        }
    }

    public static boolean combustible(ServerLevel level, BlockPos pos) {
        var planet = GalaxyData.get(level.getServer()).planet(level);
        return SealedRooms.breathable(level, pos) || planet.oxygen && planet.atmosphere > 25;
    }

    static InteractionResult relight(ItemStack stack, Level level, BlockPos pos, BlockState state) {
        if (!stack.is(Items.TORCH) && !stack.is(Items.FLINT_AND_STEEL) && !stack.is(Items.FIRE_CHARGE))
            return InteractionResult.TRY_WITH_EMPTY_HAND;
        if (level instanceof ServerLevel serverLevel && combustible(serverLevel, pos)) {
            BlockState lit = state.is(UNLIT_WALL_TORCH.get())
                    ? Blocks.WALL_TORCH
                            .defaultBlockState()
                            .setValue(WallTorchBlock.FACING, state.getValue(WallTorchBlock.FACING))
                    : Blocks.TORCH.defaultBlockState();
            level.setBlock(pos, lit, 3);
        }
        return InteractionResult.SUCCESS;
    }

    private static void placed(BlockEvent.EntityPlaceEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        BlockPos pos = event.getPos();
        BlockState state = event.getPlacedBlock();
        if (combustible(level, pos)) return;
        if (state.is(ModTags.TORCHES)) {
            event.setCanceled(true);
            return;
        }
        extinguish(level, pos, state);
    }

    private static void extinguish(ServerLevel level, BlockPos pos, BlockState state) {
        if (state.is(Blocks.TORCH)) level.setBlock(pos, UNLIT_TORCH.get().defaultBlockState(), 3);
        else if (state.is(Blocks.WALL_TORCH))
            level.setBlock(
                    pos,
                    UNLIT_WALL_TORCH
                            .get()
                            .defaultBlockState()
                            .setValue(WallTorchBlock.FACING, state.getValue(WallTorchBlock.FACING)),
                    3);
    }

    static void atmosphereLost(ServerLevel level, LongSet previous, LongSet remaining) {
        if (previous.isEmpty()) return;
        var planet = GalaxyData.get(level.getServer()).planet(level);
        if (planet.oxygen && planet.atmosphere > 25) return;
        var loss = new AirLoss(previous.iterator(), remaining);
        if (previous.size() <= 256) processAirLoss(level, loss, 256);
        else AIR_LOSS.computeIfAbsent(level, ignored -> new ArrayDeque<>()).addLast(loss);
    }

    private static void advanceAirLoss(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        var queue = AIR_LOSS.get(level);
        if (queue == null) return;
        var planet = GalaxyData.get(level.getServer()).planet(level);
        if (planet.oxygen && planet.atmosphere > 25) {
            AIR_LOSS.remove(level);
            return;
        }
        int budget = SealedRooms.CELLS_PER_TICK;
        while (budget > 0 && !queue.isEmpty()) {
            var loss = queue.getFirst();
            budget -= processAirLoss(level, loss, budget);
            if (!loss.cells.hasNext()) queue.removeFirst();
        }
        if (queue.isEmpty()) AIR_LOSS.remove(level);
    }

    private static int processAirLoss(ServerLevel level, AirLoss loss, int budget) {
        var cursor = new BlockPos.MutableBlockPos();
        LongSet remaining = loss.remaining;
        int visited = 0;
        while (visited < budget && loss.cells.hasNext()) {
            long key = loss.cells.nextLong();
            visited++;
            if (remaining.contains(key)) continue;
            var pos = cursor.set(key);
            if (!level.hasChunkAt(pos)) continue;
            BlockState state = level.getBlockState(pos);
            boolean torch = state.is(Blocks.TORCH) || state.is(Blocks.WALL_TORCH);
            boolean configured = !torch && state.is(ModTags.TORCHES);
            if (!torch && !configured || SealedRooms.breathable(level, pos)) continue;
            if (configured) {
                level.removeBlock(pos.immutable(), false);
                Block.popResource(level, pos, new ItemStack(state.getBlock()));
            } else extinguish(level, pos.immutable(), state);
        }
        return visited;
    }

    private static void drops(BlockDropsEvent event) {
        if (!AdvancedRocketryConfig.dropExtinguishedTorches()
                || !event.getState().is(UNLIT_TORCH.get()) && !event.getState().is(UNLIT_WALL_TORCH.get())) return;
        for (var drop : event.getDrops()) {
            ItemStack stack = drop.getItem();
            if (stack.is(Items.TORCH)) drop.setItem(new ItemStack(UNLIT_TORCH_ITEM.get(), stack.getCount()));
        }
    }
}
