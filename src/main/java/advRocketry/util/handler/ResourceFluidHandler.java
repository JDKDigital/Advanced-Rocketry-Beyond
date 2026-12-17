package advRocketry.util.handler;

import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.ResourceHandlerUtil;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.fluid.FluidUtil;
import net.neoforged.neoforge.transfer.transaction.Transaction;

class ResourceFluidHandler implements IFluidHandler {
    private final ResourceHandler<FluidResource> handler;

    ResourceFluidHandler(ResourceHandler<FluidResource> handler) {
        this.handler = handler;
    }

    @Override
    public int getTanks() {
        return handler.size();
    }

    @Override
    public FluidStack getFluidInTank(int tank) {
        return FluidUtil.getStack(handler, tank);
    }

    @Override
    public int getTankCapacity(int tank) {
        return handler.getCapacityAsInt(tank, FluidResource.EMPTY);
    }

    @Override
    public boolean isFluidValid(int tank, FluidStack stack) {
        return handler.isValid(tank, FluidResource.of(stack));
    }

    @Override
    public int fill(FluidStack resource, FluidAction action) {
        if (resource.isEmpty()) return 0;
        try (var transaction = Transaction.openRoot()) {
            int inserted = handler.insert(FluidResource.of(resource), resource.getAmount(), transaction);
            if (action.execute()) transaction.commit();
            return inserted;
        }
    }

    @Override
    public FluidStack drain(FluidStack resource, FluidAction action) {
        if (resource.isEmpty()) return FluidStack.EMPTY;
        try (var transaction = Transaction.openRoot()) {
            int extracted = handler.extract(FluidResource.of(resource), resource.getAmount(), transaction);
            if (action.execute()) transaction.commit();
            return extracted == 0 ? FluidStack.EMPTY : resource.copyWithAmount(extracted);
        }
    }

    @Override
    public FluidStack drain(int maxDrain, FluidAction action) {
        if (maxDrain <= 0) return FluidStack.EMPTY;
        try (var transaction = Transaction.openRoot()) {
            var extracted = ResourceHandlerUtil.extractFirst(handler, resource -> true, maxDrain, transaction);
            if (action.execute()) transaction.commit();
            return extracted == null ? FluidStack.EMPTY : extracted.resource().toStack(extracted.amount());
        }
    }
}
