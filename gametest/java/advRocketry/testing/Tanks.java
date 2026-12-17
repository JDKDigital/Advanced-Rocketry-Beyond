package advRocketry.testing;

import advRocketry.life.PressureTankItem;
import advRocketry.processing.ProcessingFluids;
import advRocketry.util.handler.IFluidHandler;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.fluids.FluidStack;

public final class Tanks {
    private Tanks() {}

    public static ItemStack fill(ItemStack tank, String fluid, int amount) {
        var handler = ((PressureTankItem) tank.getItem()).handler(tank);
        int filled = handler.fill(
                new FluidStack(ProcessingFluids.DEFINITIONS.get(fluid).source.get(), amount),
                IFluidHandler.FluidAction.EXECUTE);
        if (filled != amount) throw new IllegalStateException("Filled " + filled + " of " + amount + " " + fluid);
        return handler.getContainer();
    }
}
