package advRocketry.util.handler;

import java.util.function.Function;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.access.ItemAccess;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.SnapshotJournal;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;
import org.jspecify.annotations.Nullable;

public final class FluidItemHandler extends ResourceFluidHandler {
    private final StackAccess access;

    private FluidItemHandler(StackAccess access, ResourceHandler<FluidResource> handler) {
        super(handler);
        this.access = access;
    }

    public static @Nullable FluidItemHandler of(ItemStack stack) {
        if (stack.isEmpty()) return null;
        var access = new StackAccess(stack.copyWithCount(1));
        var handler = access.getCapability(Capabilities.Fluid.ITEM);
        return handler == null ? null : new FluidItemHandler(access, handler);
    }

    public static FluidItemHandler of(ItemStack stack, Function<ItemAccess, ResourceHandler<FluidResource>> factory) {
        var access = new StackAccess(stack.copyWithCount(1));
        return new FluidItemHandler(access, factory.apply(access));
    }

    public ItemStack getContainer() {
        return access.stack;
    }

    public FluidStack getFluid() {
        return getTanks() == 0 ? FluidStack.EMPTY : getFluidInTank(0);
    }

    private static final class StackAccess extends SnapshotJournal<ItemStack> implements ItemAccess {
        private ItemStack stack;

        private StackAccess(ItemStack stack) {
            this.stack = stack;
        }

        @Override
        protected ItemStack createSnapshot() {
            return stack.copy();
        }

        @Override
        protected void revertToSnapshot(ItemStack snapshot) {
            stack = snapshot;
        }

        @Override
        public ItemResource getResource() {
            return ItemResource.of(stack);
        }

        @Override
        public int getAmount() {
            return stack.getCount();
        }

        @Override
        public int insert(ItemResource resource, int amount, TransactionContext transaction) {
            if (resource.isEmpty() || amount <= 0) return 0;
            if (!stack.isEmpty() && !resource.matches(stack)) return 0;
            int moved = Math.min(amount, resource.getMaxStackSize() - stack.getCount());
            if (moved <= 0) return 0;
            updateSnapshots(transaction);
            stack = resource.toStack(stack.getCount() + moved);
            return moved;
        }

        @Override
        public int extract(ItemResource resource, int amount, TransactionContext transaction) {
            if (resource.isEmpty() || amount <= 0 || !resource.matches(stack)) return 0;
            int moved = Math.min(amount, stack.getCount());
            updateSnapshots(transaction);
            stack = stack.copyWithCount(stack.getCount() - moved);
            return moved;
        }
    }
}
