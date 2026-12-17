// SPDX-License-Identifier: MIT
// Copyright (c) 2026 Saymayhem LLC. See NOTICE.md for original source notices.

package advRocketry.processing;

import advRocketry.util.ClientSync;
import advRocketry.util.HandlerBridge;
import advRocketry.util.TagBlockEntity;
import advRocketry.util.TagIo;
import advRocketry.util.handler.IEnergyStorage;
import advRocketry.util.handler.ItemStackHandler;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.component.CookingFuel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.level.storage.loot.providers.number.ints.ResolvableInt;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.loot.NeoForgeLootContextParams;

/** Solid-fuel generator with a 10,000 FE buffer. */
public final class CoalGeneratorBlockEntity extends TagBlockEntity implements MenuProvider {
    public static final int FE_PER_TICK = 80;
    private int energy;
    private final ClientSync clientSync = new ClientSync();
    private int burnTime;
    public final ItemStackHandler fuel = new ItemStackHandler(1) {
        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return accepts(stack);
        }

        @Override
        protected void onContentsChanged(int slot) {
            setChanged();
        }
    };
    public final IEnergyStorage output = new HandlerBridge.EnergyView() {
        @Override
        protected void restore(int saved) {
            energy = saved;
        }

        @Override
        public int receiveEnergy(int amount, boolean simulate) {
            return 0;
        }

        @Override
        public int extractEnergy(int amount, boolean simulate) {
            int extracted = Math.min(Math.max(0, amount), energy);
            if (!simulate && extracted > 0) {
                energy -= extracted;
                setChanged();
            }
            return extracted;
        }

        @Override
        public int getEnergyStored() {
            return energy;
        }

        @Override
        public int getMaxEnergyStored() {
            return 10000;
        }

        @Override
        public boolean canExtract() {
            return true;
        }

        @Override
        public boolean canReceive() {
            return false;
        }
    };

    private final NeighbourEnergy neighbours = new NeighbourEnergy(this);

    public CoalGeneratorBlockEntity(BlockPos pos, BlockState state) {
        super(MachinePorts.COAL_GENERATOR_ENTITY.get(), pos, state);
    }

    @Override
    public void onLoad() {
        super.onLoad();
        neighbours.load();
    }

    public boolean accepts(ItemStack stack) {
        return level != null && !stack.isEmpty() && stack.has(DataComponents.COOKING_FUEL);
    }

    @Override
    public void preRemoveSideEffects(BlockPos pos, BlockState state) {
        super.preRemoveSideEffects(pos, state);
        if (level == null) return;
        ItemStack stored = fuel.getStackInSlot(0).copy();
        fuel.setStackInSlot(0, ItemStack.EMPTY);
        Block.popResource(level, pos, stored);
    }

    private int burnDuration(ServerLevel level, ItemStack stack) {
        var context = new LootContext.Builder(new LootParams.Builder(level)
                        .withParameter(LootContextParams.BLOCK_STATE, getBlockState())
                        .withParameter(LootContextParams.BLOCK_ENTITY, this)
                        .withParameter(LootContextParams.ORIGIN, Vec3.atCenterOf(worldPosition))
                        .withParameter(LootContextParams.CONTAINER, new SimpleContainer(stack.copy()))
                        .withOptionalParameter(NeoForgeLootContextParams.QUERIED_STACK, stack)
                        .create(LootContextParamSets.CONTAINER_PROCESS))
                .create(Optional.empty());
        return ResolvableInt.getFromItem(stack, DataComponents.COOKING_FUEL, CookingFuel::burnTime, context, 0);
    }

    public int energyStored() {
        return energy;
    }

    public int burnTime() {
        return burnTime;
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("block.adv_rocketry.coal_generator");
    }

    @Override
    public AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) {
        return new CoalGeneratorMenu(id, inventory, worldPosition);
    }

    public void tick() {
        if (level == null || level.isClientSide()) return;
        clientSync.update(this, energy);
        if (burnTime == 0
                && energy <= 10000 - FE_PER_TICK
                && !fuel.getStackInSlot(0).isEmpty()) {
            ItemStack stack = fuel.getStackInSlot(0);
            int duration = burnDuration((ServerLevel) level, stack);
            if (duration > 0) {
                burnTime = duration;
                ItemStackTemplate remainderTemplate = stack.getItem().getCraftingRemainder(stack);
                ItemStack remainder = remainderTemplate == null ? ItemStack.EMPTY : remainderTemplate.create();
                fuel.extractItem(0, 1, false);
                if (!remainder.isEmpty()) {
                    if (fuel.getStackInSlot(0).isEmpty()) fuel.setStackInSlot(0, remainder);
                    else Block.popResource(level, worldPosition.above(), remainder);
                }
            }
        }
        if (burnTime > 0 && energy <= 10000 - FE_PER_TICK) {
            burnTime--;
            energy += FE_PER_TICK;
            setChanged();
        }
        neighbours.push(output);
        if (level.getGameTime() % 20 == 0)
            level.updateNeighbourForOutputSignal(worldPosition, getBlockState().getBlock());
    }

    @Override
    protected void saveTag(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveTag(tag, registries);
        tag.putInt("energy", energy);
        tag.putInt("burn_time", burnTime);
        tag.put("fuel", TagIo.save(fuel, registries));
    }

    @Override
    protected void loadTag(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadTag(tag, registries);
        energy = Math.clamp(tag.getIntOr("energy", 0), 0, 10000);
        burnTime = Math.max(0, tag.getIntOr("burn_time", 0));
        if (tag.contains("fuel")) TagIo.load(fuel, registries, tag.getCompoundOrEmpty("fuel"));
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
