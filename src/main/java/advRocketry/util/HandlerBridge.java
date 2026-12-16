package advRocketry.util;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.EnergyStorage;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.IItemHandlerModifiable;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.energy.EnergyHandler;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.SnapshotJournal;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;
import org.jspecify.annotations.Nullable;

@SuppressWarnings({"deprecation", "removal"})
public final class HandlerBridge {
    private HandlerBridge() {}

    public static ResourceHandler<ItemResource> item(IItemHandler handler) {
        return new ItemBridge(handler);
    }

    public static ResourceHandler<FluidResource> fluid(IFluidHandler handler) {
        return FluidBridge.of(handler);
    }

    public static EnergyHandler energy(IEnergyStorage handler) {
        return new EnergyBridge(handler);
    }

    public static @Nullable IItemHandler legacyItem(@Nullable ResourceHandler<ItemResource> handler) {
        if (handler == null) return null;
        return handler instanceof ItemBridge bridge ? bridge.handler : IItemHandler.of(handler);
    }

    public static @Nullable IFluidHandler legacyFluid(@Nullable ResourceHandler<FluidResource> handler) {
        if (handler == null) return null;
        return handler instanceof FluidBridge<?> bridge ? bridge.handler : IFluidHandler.of(handler);
    }

    public static @Nullable IEnergyStorage legacyEnergy(@Nullable EnergyHandler handler) {
        if (handler == null) return null;
        return handler instanceof EnergyBridge bridge ? bridge.handler : IEnergyStorage.of(handler);
    }

    public static @Nullable IItemHandler itemAt(Level level, BlockPos pos, @Nullable Direction side) {
        return legacyItem(level.getCapability(Capabilities.Item.BLOCK, pos, side));
    }

    public static @Nullable IFluidHandler fluidAt(Level level, BlockPos pos, @Nullable Direction side) {
        return legacyFluid(level.getCapability(Capabilities.Fluid.BLOCK, pos, side));
    }

    public static @Nullable IEnergyStorage energyAt(Level level, BlockPos pos, @Nullable Direction side) {
        return legacyEnergy(level.getCapability(Capabilities.Energy.BLOCK, pos, side));
    }

    public abstract static class ItemView implements IItemHandler {
        private final IItemHandlerModifiable backing;

        protected ItemView(IItemHandlerModifiable backing) {
            this.backing = backing;
        }
    }

    private static final class ItemBridge extends SnapshotJournal<List<ItemStack>>
            implements ResourceHandler<ItemResource> {
        private final IItemHandler handler;
        private final IItemHandlerModifiable backing;

        private ItemBridge(IItemHandler handler) {
            this.handler = handler;
            if (handler instanceof IItemHandlerModifiable modifiable) backing = modifiable;
            else if (handler instanceof ItemView view) backing = view.backing;
            else
                throw new IllegalArgumentException("Item handler "
                        + handler.getClass().getName() + " has no inventory to restore after an aborted transfer");
        }

        @Override
        protected List<ItemStack> createSnapshot() {
            var copy = new ArrayList<ItemStack>(backing.getSlots());
            for (int slot = 0; slot < backing.getSlots(); slot++)
                copy.add(backing.getStackInSlot(slot).copy());
            return copy;
        }

        @Override
        protected void revertToSnapshot(List<ItemStack> snapshot) {
            for (int slot = 0; slot < snapshot.size() && slot < backing.getSlots(); slot++)
                backing.setStackInSlot(slot, snapshot.get(slot).copy());
        }

        @Override
        public int size() {
            return handler.getSlots();
        }

        @Override
        public ItemResource getResource(int index) {
            return ItemResource.of(handler.getStackInSlot(index));
        }

        @Override
        public long getAmountAsLong(int index) {
            return handler.getStackInSlot(index).getCount();
        }

        @Override
        public long getCapacityAsLong(int index, ItemResource resource) {
            int limit = handler.getSlotLimit(index);
            return resource.isEmpty() ? limit : Math.min(limit, resource.getMaxStackSize());
        }

        @Override
        public boolean isValid(int index, ItemResource resource) {
            return handler.isItemValid(index, resource.toStack(1));
        }

        @Override
        public int insert(int index, ItemResource resource, int amount, TransactionContext transaction) {
            if (resource.isEmpty() || amount <= 0) return 0;
            updateSnapshots(transaction);
            var remainder = handler.insertItem(index, resource.toStack(amount), false);
            return amount - remainder.getCount();
        }

        @Override
        public int extract(int index, ItemResource resource, int amount, TransactionContext transaction) {
            if (resource.isEmpty() || amount <= 0) return 0;
            if (!resource.matches(handler.getStackInSlot(index))) return 0;
            updateSnapshots(transaction);
            return handler.extractItem(index, amount, false).getCount();
        }
    }

    public abstract static class FluidView<S> implements IFluidHandler {
        protected abstract S save();

        protected abstract void restore(S saved);
    }

    public abstract static class TankView extends FluidView<FluidStack> {
        private final FluidTank tank;

        protected TankView(FluidTank tank) {
            this.tank = tank;
        }

        @Override
        protected FluidStack save() {
            return tank.getFluid().copy();
        }

        @Override
        protected void restore(FluidStack saved) {
            tank.setFluid(saved.copy());
        }
    }

    private static final class FluidBridge<S> extends SnapshotJournal<S> implements ResourceHandler<FluidResource> {
        private final IFluidHandler handler;
        private final Supplier<S> save;
        private final Consumer<S> restore;

        private FluidBridge(IFluidHandler handler, Supplier<S> save, Consumer<S> restore) {
            this.handler = handler;
            this.save = save;
            this.restore = restore;
        }

        private static FluidBridge<?> of(IFluidHandler handler) {
            if (handler instanceof FluidTank tank)
                return new FluidBridge<>(handler, () -> tank.getFluid().copy(), saved -> tank.setFluid(saved.copy()));
            if (handler instanceof FluidView<?> view) return of(view);
            throw new IllegalArgumentException("Fluid handler "
                    + handler.getClass().getName() + " has no tank to restore after an aborted transfer");
        }

        private static <S> FluidBridge<S> of(FluidView<S> view) {
            return new FluidBridge<>(view, view::save, view::restore);
        }

        @Override
        protected S createSnapshot() {
            return save.get();
        }

        @Override
        protected void revertToSnapshot(S snapshot) {
            restore.accept(snapshot);
        }

        @Override
        public int size() {
            return handler.getTanks();
        }

        @Override
        public FluidResource getResource(int index) {
            return FluidResource.of(handler.getFluidInTank(index));
        }

        @Override
        public long getAmountAsLong(int index) {
            return handler.getFluidInTank(index).getAmount();
        }

        @Override
        public long getCapacityAsLong(int index, FluidResource resource) {
            return handler.getTankCapacity(index);
        }

        @Override
        public boolean isValid(int index, FluidResource resource) {
            return handler.isFluidValid(index, resource.toStack(1));
        }

        @Override
        public int insert(int index, FluidResource resource, int amount, TransactionContext transaction) {
            if (resource.isEmpty() || amount <= 0) return 0;
            var present = handler.getFluidInTank(index);
            if (!present.isEmpty() && !resource.matches(present)) return 0;
            if (!handler.isFluidValid(index, resource.toStack(1))) return 0;
            return insert(resource, amount, transaction);
        }

        @Override
        public int insert(FluidResource resource, int amount, TransactionContext transaction) {
            if (resource.isEmpty() || amount <= 0) return 0;
            updateSnapshots(transaction);
            return handler.fill(resource.toStack(amount), FluidAction.EXECUTE);
        }

        @Override
        public int extract(int index, FluidResource resource, int amount, TransactionContext transaction) {
            if (resource.isEmpty() || amount <= 0) return 0;
            if (!resource.matches(handler.getFluidInTank(index))) return 0;
            return extract(resource, amount, transaction);
        }

        @Override
        public int extract(FluidResource resource, int amount, TransactionContext transaction) {
            if (resource.isEmpty() || amount <= 0) return 0;
            updateSnapshots(transaction);
            return handler.drain(resource.toStack(amount), FluidAction.EXECUTE).getAmount();
        }
    }

    public abstract static class EnergyView implements IEnergyStorage {
        protected abstract void restore(int energy);
    }

    private static final class EnergyBridge extends SnapshotJournal<Integer> implements EnergyHandler {
        private final IEnergyStorage handler;

        private EnergyBridge(IEnergyStorage handler) {
            this.handler = handler;
            if (!(handler instanceof EnergyStorage) && !(handler instanceof EnergyView))
                throw new IllegalArgumentException("Energy handler "
                        + handler.getClass().getName() + " has no buffer to restore after an aborted transfer");
        }

        @Override
        protected Integer createSnapshot() {
            return handler.getEnergyStored();
        }

        @Override
        protected void revertToSnapshot(Integer snapshot) {
            if (handler instanceof MachineEnergy machine) {
                machine.setEnergy(snapshot);
            } else if (handler instanceof EnergyStorage storage) {
                var saved = new CompoundTag();
                saved.putInt("energy", snapshot);
                storage.deserialize(TagIo.input(RegistryAccess.EMPTY, saved));
            } else if (handler instanceof EnergyView view) {
                view.restore(snapshot);
            }
        }

        @Override
        public long getAmountAsLong() {
            return handler.getEnergyStored();
        }

        @Override
        public long getCapacityAsLong() {
            return handler.getMaxEnergyStored();
        }

        @Override
        public int insert(int amount, TransactionContext transaction) {
            if (amount <= 0) return 0;
            updateSnapshots(transaction);
            return handler.receiveEnergy(amount, false);
        }

        @Override
        public int extract(int amount, TransactionContext transaction) {
            if (amount <= 0) return 0;
            updateSnapshots(transaction);
            return handler.extractEnergy(amount, false);
        }
    }
}
