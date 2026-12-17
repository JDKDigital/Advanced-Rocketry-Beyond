package advRocketry.util.handler;

import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.component.ItemContainerContents;

public class ComponentItemHandler implements IItemHandlerModifiable {
    protected final ItemStack parent;
    protected final DataComponentType<ItemContainerContents> component;
    protected final int size;

    public ComponentItemHandler(ItemStack parent, DataComponentType<ItemContainerContents> component, int size) {
        this.parent = parent;
        this.component = component;
        this.size = size;
    }

    @Override
    public int getSlots() {
        return size;
    }

    @Override
    public ItemStack getStackInSlot(int slot) {
        return stackIn(contents(), slot);
    }

    @Override
    public void setStackInSlot(int slot, ItemStack stack) {
        validateSlotIndex(slot);
        if (!isItemValid(slot, stack)) throw new RuntimeException("Invalid stack " + stack + " for slot " + slot);
        ItemContainerContents contents = contents();
        if (!ItemStack.matches(stack, stackIn(contents, slot))) update(contents, stack, slot);
    }

    @Override
    public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
        validateSlotIndex(slot);
        if (stack.isEmpty()) return ItemStack.EMPTY;
        if (!isItemValid(slot, stack)) return stack;
        ItemContainerContents contents = contents();
        ItemStack existing = stackIn(contents, slot);
        int limit = Math.min(getSlotLimit(slot), stack.getMaxStackSize());
        if (!existing.isEmpty()) {
            if (!ItemStack.isSameItemSameComponents(stack, existing)) return stack;
            limit -= existing.getCount();
        }
        if (limit <= 0) return stack;
        int inserted = Math.min(limit, stack.getCount());
        if (!simulate) update(contents, stack.copyWithCount(existing.getCount() + inserted), slot);
        return stack.copyWithCount(stack.getCount() - inserted);
    }

    @Override
    public ItemStack extractItem(int slot, int amount, boolean simulate) {
        validateSlotIndex(slot);
        if (amount == 0) return ItemStack.EMPTY;
        ItemContainerContents contents = contents();
        ItemStack existing = stackIn(contents, slot);
        if (existing.isEmpty()) return ItemStack.EMPTY;
        int taken = Math.min(amount, existing.getCount());
        if (!simulate) update(contents, existing.copyWithCount(existing.getCount() - taken), slot);
        return existing.copyWithCount(taken);
    }

    @Override
    public int getSlotLimit(int slot) {
        return Item.ABSOLUTE_MAX_STACK_SIZE;
    }

    @Override
    public boolean isItemValid(int slot, ItemStack stack) {
        return stack.canFitInsideContainerItems();
    }

    protected ItemContainerContents contents() {
        return parent.getOrDefault(component, ItemContainerContents.EMPTY);
    }

    private ItemStack stackIn(ItemContainerContents contents, int slot) {
        validateSlotIndex(slot);
        return slot >= contents.getSlots()
                ? ItemStack.EMPTY
                : contents.getTemplateInSlot(slot)
                        .map(ItemStackTemplate::create)
                        .orElse(ItemStack.EMPTY);
    }

    private void update(ItemContainerContents contents, ItemStack stack, int slot) {
        NonNullList<ItemStack> items = NonNullList.withSize(Math.max(contents.getSlots(), size), ItemStack.EMPTY);
        contents.copyInto(items);
        items.set(slot, stack);
        parent.set(component, ItemContainerContents.fromItems(items));
    }

    private void validateSlotIndex(int slot) {
        if (slot < 0 || slot >= size)
            throw new RuntimeException("Slot " + slot + " not in valid range - [0," + size + ")");
    }
}
