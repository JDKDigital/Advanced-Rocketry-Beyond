package advRocketry.util.handler;

import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

public final class ItemHandlerHelper {
    private ItemHandlerHelper() {}

    public static ItemStack insertItem(@Nullable IItemHandler handler, ItemStack stack, boolean simulate) {
        if (handler == null || stack.isEmpty()) return stack;
        for (int slot = 0; slot < handler.getSlots() && !stack.isEmpty(); slot++)
            stack = handler.insertItem(slot, stack, simulate);
        return stack;
    }

    public static ItemStack insertItemStacked(@Nullable IItemHandler handler, ItemStack stack, boolean simulate) {
        if (handler == null || stack.isEmpty()) return stack;
        if (!stack.isStackable()) return insertItem(handler, stack, simulate);
        int slots = handler.getSlots();
        for (int slot = 0; slot < slots && !stack.isEmpty(); slot++)
            if (ItemStack.isSameItemSameComponents(handler.getStackInSlot(slot), stack))
                stack = handler.insertItem(slot, stack, simulate);
        for (int slot = 0; slot < slots && !stack.isEmpty(); slot++)
            if (handler.getStackInSlot(slot).isEmpty()) stack = handler.insertItem(slot, stack, simulate);
        return stack;
    }
}
