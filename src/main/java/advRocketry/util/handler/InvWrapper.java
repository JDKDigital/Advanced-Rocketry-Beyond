package advRocketry.util.handler;

import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;

public class InvWrapper implements IItemHandlerModifiable {
    private final Container container;

    public InvWrapper(Container container) {
        this.container = container;
    }

    public Container getInv() {
        return container;
    }

    @Override
    public int getSlots() {
        return container.getContainerSize();
    }

    @Override
    public ItemStack getStackInSlot(int slot) {
        return container.getItem(slot);
    }

    @Override
    public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
        if (stack.isEmpty()) return ItemStack.EMPTY;
        ItemStack existing = container.getItem(slot);
        if (!existing.isEmpty()) {
            if (existing.getCount() >= Math.min(existing.getMaxStackSize(), getSlotLimit(slot))) return stack;
            if (!ItemStack.isSameItemSameComponents(stack, existing)) return stack;
        }
        if (!container.canPlaceItem(slot, stack)) return stack;
        int room = Math.min(stack.getMaxStackSize(), getSlotLimit(slot)) - existing.getCount();
        int moved = Math.min(room, stack.getCount());
        if (moved <= 0) return stack;
        if (!simulate) {
            container.setItem(slot, stack.copyWithCount(existing.getCount() + moved));
            container.setChanged();
        }
        return moved == stack.getCount() ? ItemStack.EMPTY : stack.copyWithCount(stack.getCount() - moved);
    }

    @Override
    public ItemStack extractItem(int slot, int amount, boolean simulate) {
        if (amount == 0) return ItemStack.EMPTY;
        ItemStack existing = container.getItem(slot);
        if (existing.isEmpty()) return ItemStack.EMPTY;
        if (simulate) return existing.copyWithCount(Math.min(existing.getCount(), amount));
        ItemStack removed = container.removeItem(slot, Math.min(existing.getCount(), amount));
        container.setChanged();
        return removed;
    }

    @Override
    public void setStackInSlot(int slot, ItemStack stack) {
        container.setItem(slot, stack);
    }

    @Override
    public int getSlotLimit(int slot) {
        return container.getMaxStackSize();
    }

    @Override
    public boolean isItemValid(int slot, ItemStack stack) {
        return container.canPlaceItem(slot, stack);
    }
}
