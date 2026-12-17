package advRocketry.util.handler;

import net.minecraft.world.item.ItemStack;

public class CombinedInvWrapper implements IItemHandlerModifiable {
    private final IItemHandlerModifiable[] handlers;
    private final int[] ends;
    private final int slots;

    public CombinedInvWrapper(IItemHandlerModifiable... handlers) {
        this.handlers = handlers;
        this.ends = new int[handlers.length];
        int total = 0;
        for (int i = 0; i < handlers.length; i++) {
            total += handlers[i].getSlots();
            ends[i] = total;
        }
        this.slots = total;
    }

    private int handlerIndex(int slot) {
        if (slot < 0) return -1;
        for (int i = 0; i < ends.length; i++) if (slot < ends[i]) return i;
        return -1;
    }

    private int localSlot(int slot, int index) {
        return index <= 0 ? slot : slot - ends[index - 1];
    }

    @Override
    public int getSlots() {
        return slots;
    }

    @Override
    public void setStackInSlot(int slot, ItemStack stack) {
        int index = handlerIndex(slot);
        if (index >= 0) handlers[index].setStackInSlot(localSlot(slot, index), stack);
    }

    @Override
    public ItemStack getStackInSlot(int slot) {
        int index = handlerIndex(slot);
        return index < 0 ? ItemStack.EMPTY : handlers[index].getStackInSlot(localSlot(slot, index));
    }

    @Override
    public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
        int index = handlerIndex(slot);
        return index < 0 ? stack : handlers[index].insertItem(localSlot(slot, index), stack, simulate);
    }

    @Override
    public ItemStack extractItem(int slot, int amount, boolean simulate) {
        int index = handlerIndex(slot);
        return index < 0 ? ItemStack.EMPTY : handlers[index].extractItem(localSlot(slot, index), amount, simulate);
    }

    @Override
    public int getSlotLimit(int slot) {
        int index = handlerIndex(slot);
        return index < 0 ? 0 : handlers[index].getSlotLimit(localSlot(slot, index));
    }

    @Override
    public boolean isItemValid(int slot, ItemStack stack) {
        int index = handlerIndex(slot);
        return index >= 0 && handlers[index].isItemValid(localSlot(slot, index), stack);
    }
}
