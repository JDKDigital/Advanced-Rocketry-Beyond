// SPDX-License-Identifier: MIT
// Copyright (c) 2026 Saymayhem LLC. See NOTICE.md for original source notices.

package advRocketry.processing;

import advRocketry.util.HandlerBridge;
import advRocketry.util.handler.FluidItemHandler;
import advRocketry.util.handler.FluidTank;
import advRocketry.util.handler.IFluidHandler;
import advRocketry.util.handler.IItemHandler;
import advRocketry.util.handler.ItemStackHandler;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.fluids.FluidStack;
import org.jspecify.annotations.Nullable;

/** Two-slot container exchange shared by native fluid hatches. */
public final class FluidContainers {
    private FluidContainers() {}

    public static void process(ItemStackHandler inventory, FluidTank tank) {
        process(inventory, tank, true);
    }

    public static void emptyInto(ItemStackHandler inventory, FluidTank tank) {
        process(inventory, tank, false);
    }

    private static void process(ItemStackHandler inventory, FluidTank tank, boolean allowFilling) {
        ItemStack input = inventory.getStackInSlot(0);
        var container = FluidItemHandler.of(input);
        if (container == null || container.getTanks() == 0) return;
        FluidStack contents = container.getFluidInTank(0);
        if (!allowFilling && contents.isEmpty()) return;
        boolean empty = !allowFilling
                || !contents.isEmpty() && (contents.getAmount() >= container.getTankCapacity(0) || tank.isEmpty());
        var simulated = exchange(input, tank, empty, false);
        if (simulated == null || !inventory.insertItem(1, simulated, true).isEmpty()) return;
        var result = exchange(input, tank, empty, true);
        if (result == null) return;
        inventory.extractItem(0, 1, false);
        inventory.insertItem(1, result, false);
    }

    private static @Nullable ItemStack exchange(ItemStack input, FluidTank tank, boolean empty, boolean execute) {
        var container = FluidItemHandler.of(input);
        if (container == null) return null;
        IFluidHandler from = empty ? container : tank;
        IFluidHandler to = empty ? tank : container;
        var tankAction = execute ? IFluidHandler.FluidAction.EXECUTE : IFluidHandler.FluidAction.SIMULATE;
        FluidStack offered = from.drain(Integer.MAX_VALUE, IFluidHandler.FluidAction.SIMULATE);
        if (offered.isEmpty()) return null;
        int accepted = to.fill(offered, IFluidHandler.FluidAction.SIMULATE);
        if (accepted <= 0) return null;
        FluidStack drained =
                from.drain(offered.copyWithAmount(accepted), empty ? IFluidHandler.FluidAction.EXECUTE : tankAction);
        if (drained.isEmpty()) return null;
        if (to.fill(drained, empty ? tankAction : IFluidHandler.FluidAction.EXECUTE) <= 0) return null;
        return container.getContainer();
    }

    public static IItemHandler automation(ItemStackHandler inventory) {
        return new HandlerBridge.ItemView(inventory) {
            @Override
            public int getSlots() {
                return 2;
            }

            @Override
            public ItemStack getStackInSlot(int slot) {
                return inventory.getStackInSlot(slot);
            }

            @Override
            public int getSlotLimit(int slot) {
                return inventory.getSlotLimit(slot);
            }

            @Override
            public boolean isItemValid(int slot, ItemStack stack) {
                return slot == 0 && FluidItemHandler.of(stack) != null;
            }

            @Override
            public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
                return isItemValid(slot, stack) ? inventory.insertItem(slot, stack, simulate) : stack;
            }

            @Override
            public ItemStack extractItem(int slot, int amount, boolean simulate) {
                return slot == 1 ? inventory.extractItem(slot, amount, simulate) : ItemStack.EMPTY;
            }
        };
    }
}
