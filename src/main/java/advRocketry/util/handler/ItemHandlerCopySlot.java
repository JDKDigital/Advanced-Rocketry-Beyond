package advRocketry.util.handler;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.world.inventory.StackCopySlot;

public class ItemHandlerCopySlot extends StackCopySlot {
    private final SlotItemHandler slot;

    public ItemHandlerCopySlot(IItemHandler itemHandler, int index, int x, int y) {
        super(index, x, y);
        slot = new SlotItemHandler(itemHandler, index, x, y);
    }

    @Override
    public boolean mayPlace(ItemStack stack) {
        return slot.mayPlace(stack);
    }

    @Override
    protected ItemStack getStackCopy() {
        return slot.getItem();
    }

    @Override
    protected void setStackCopy(ItemStack stack) {
        ((IItemHandlerModifiable) slot.getItemHandler()).setStackInSlot(slot.index, stack);
    }

    @Override
    public void onQuickCraft(ItemStack oldStack, ItemStack newStack) {}

    @Override
    public int getMaxStackSize() {
        return slot.getMaxStackSize();
    }

    @Override
    public int getMaxStackSize(ItemStack stack) {
        return slot.getMaxStackSize(stack);
    }

    @Override
    public boolean mayPickup(Player player) {
        return slot.mayPickup(player);
    }

    @Override
    public boolean isSameInventory(Slot other) {
        return slot.isSameInventory(other);
    }

    public IItemHandler getItemHandler() {
        return slot.getItemHandler();
    }
}
