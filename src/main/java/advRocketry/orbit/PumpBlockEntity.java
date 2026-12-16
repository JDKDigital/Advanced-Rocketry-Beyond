// SPDX-License-Identifier: MIT
// Copyright (c) 2026 Saymayhem LLC. See NOTICE.md for original source notices.

package advRocketry.orbit;

import advRocketry.util.ClientSync;
import advRocketry.util.HandlerBridge;
import advRocketry.util.MachineEnergy;
import advRocketry.util.TagBlockEntity;
import advRocketry.util.TagIo;
import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.BucketPickup;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.FluidUtil;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;

/** One-thousand-FE pump, sixteen-bucket buffer and bounded upward flood search. */
public final class PumpBlockEntity extends TagBlockEntity {
    public final MachineEnergy energy = MachineEnergy.consumer(1000, this::setChanged);
    private final ClientSync clientSync = new ClientSync();
    public final FluidTank tank = new FluidTank(16000) {
        @Override
        protected void onContentsChanged() {
            setChanged();
        }
    };
    private final ArrayDeque<BlockPos> cache = new ArrayDeque<>();

    public PumpBlockEntity(BlockPos pos, BlockState state) {
        super(OrbitalRegistry.PUMP_ENTITY.get(), pos, state);
    }

    public void tick() {
        if (!(level instanceof ServerLevel server)) return;
        clientSync.update(this, energy.getEnergyStored() * 31L + tank.getFluidAmount());
        for (Direction direction : Direction.values()) {
            if (tank.isEmpty()) break;
            IFluidHandler output =
                    HandlerBridge.fluidAt(server, worldPosition.relative(direction), direction.getOpposite());
            if (output == null) continue;
            FluidStack offered = tank.getFluid().copyWithAmount(Math.min(1000, tank.getFluidAmount()));
            int accepted = output.fill(offered, IFluidHandler.FluidAction.SIMULATE);
            if (accepted > 0) {
                FluidStack drained = tank.drain(accepted, IFluidHandler.FluidAction.EXECUTE);
                output.fill(drained, IFluidHandler.FluidAction.EXECUTE);
            }
        }
        int frequency = energy.getEnergyStored() > 500 ? 1 : 10;
        if (server.getGameTime() % frequency != 0
                || energy.consume(100, true) < 100
                || tank.getCapacity() - tank.getFluidAmount() < 1000) return;
        BlockPos source = nextSource(server);
        if (source == null) return;
        BlockState state = server.getBlockState(source);
        if (!(state.getBlock() instanceof BucketPickup pickup)) return;
        Fluid fluid = server.getFluidState(source).getType();
        if (tank.fill(new FluidStack(fluid, 1000), IFluidHandler.FluidAction.SIMULATE) < 1000) return;
        FluidStack taken = FluidUtil.getFluidContained(pickup.pickupBlock(null, server, source, state))
                .orElse(FluidStack.EMPTY);
        if (taken.isEmpty()) return;
        tank.fill(taken, IFluidHandler.FluidAction.EXECUTE);
        energy.consume(100, false);
        setChanged();
    }

    private BlockPos nextSource(ServerLevel server) {
        while (!cache.isEmpty()) {
            BlockPos next = cache.removeFirst();
            if (server.hasChunkAt(next)
                    && server.getFluidState(next).isSource()
                    && server.getBlockState(next).getBlock() instanceof BucketPickup
                    && (tank.isEmpty()
                            || tank.getFluid()
                                    .getFluid()
                                    .isSame(server.getFluidState(next).getType()))) return next;
        }
        BlockPos first = worldPosition.below();
        while (first.getY() > server.getMinY() && server.hasChunkAt(first) && server.isEmptyBlock(first))
            first = first.below();
        if (!server.hasChunkAt(first) || server.getFluidState(first).isEmpty()) return null;
        Fluid fluid = server.getFluidState(first).getType();
        if (!tank.isEmpty() && !tank.getFluid().getFluid().isSame(fluid)) return null;
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        Set<BlockPos> visited = new HashSet<>();
        queue.add(first);
        while (!queue.isEmpty() && visited.size() < 4096) {
            BlockPos pos = queue.removeFirst();
            if (pos.distSqr(first) > 64 * 64 || !visited.add(pos) || !server.hasChunkAt(pos)) continue;
            var state = server.getFluidState(pos);
            if (state.isEmpty() || !state.getType().isSame(fluid)) continue;
            if (state.isSource() && server.getBlockState(pos).getBlock() instanceof BucketPickup) cache.addFirst(pos);
            queue.add(pos.west());
            queue.add(pos.east());
            queue.add(pos.north());
            queue.add(pos.south());
            queue.add(pos.above());
        }
        return cache.isEmpty() ? null : cache.removeFirst();
    }

    public IFluidHandler outputTank() {
        return new HandlerBridge.TankView(tank) {
            @Override
            public int getTanks() {
                return 1;
            }

            @Override
            public FluidStack getFluidInTank(int slot) {
                return tank.getFluid();
            }

            @Override
            public int getTankCapacity(int slot) {
                return tank.getCapacity();
            }

            @Override
            public boolean isFluidValid(int slot, FluidStack stack) {
                return false;
            }

            @Override
            public int fill(FluidStack stack, FluidAction action) {
                return 0;
            }

            @Override
            public FluidStack drain(FluidStack stack, FluidAction action) {
                return tank.drain(stack, action);
            }

            @Override
            public FluidStack drain(int maximum, FluidAction action) {
                return tank.drain(maximum, action);
            }
        };
    }

    @Override
    protected void saveTag(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveTag(tag, registries);
        tag.put("energy", TagIo.save(energy, registries));
        tag.put("tank", TagIo.save(tank, registries));
    }

    @Override
    protected void loadTag(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadTag(tag, registries);
        if (tag.contains("energy")) TagIo.load(energy, registries, tag.get("energy"));
        if (tag.contains("tank")) TagIo.load(tank, registries, tag.getCompoundOrEmpty("tank"));
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return saveWithoutMetadata(registries);
    }

    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
