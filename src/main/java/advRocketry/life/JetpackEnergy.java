package advRocketry.life;

import advRocketry.ModComponents;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.energy.IEnergyStorage;

record JetpackEnergy(ItemStack stack) implements IEnergyStorage {
    private ItemStack jetpack() {
        return stack.getItem() instanceof SpaceSuitItem
                ? SpaceSuitItem.findModule(stack, module -> module.getItem() instanceof ElectricJetpackItem)
                : stack;
    }

    private int change(int amount, boolean simulate) {
        ItemStack jetpack = jetpack();
        if (jetpack.isEmpty()) return 0;
        int stored = ElectricJetpackItem.energy(jetpack);
        int next = (int) Mth.clamp((long) stored + amount, 0, ElectricJetpackItem.CAPACITY);
        if (!simulate && next != stored) {
            if (stack.getItem() instanceof SpaceSuitItem suit) {
                ItemStack changed = jetpack.copy();
                changed.set(ModComponents.JETPACK_ENERGY, next);
                suit.replaceModule(stack, module -> module.getItem() instanceof ElectricJetpackItem, changed);
            } else stack.set(ModComponents.JETPACK_ENERGY, next);
        }
        return Math.abs(next - stored);
    }

    boolean thrust() {
        return getEnergyStored() >= ElectricJetpackItem.THRUST_COST
                && change(-ElectricJetpackItem.THRUST_COST, false) > 0;
    }

    @Override
    public int receiveEnergy(int amount, boolean simulate) {
        return amount <= 0 ? 0 : change(amount, simulate);
    }

    @Override
    public int extractEnergy(int amount, boolean simulate) {
        return 0;
    }

    @Override
    public int getEnergyStored() {
        ItemStack jetpack = jetpack();
        return jetpack.isEmpty() ? 0 : ElectricJetpackItem.energy(jetpack);
    }

    @Override
    public int getMaxEnergyStored() {
        return jetpack().isEmpty() ? 0 : ElectricJetpackItem.CAPACITY;
    }

    @Override
    public boolean canExtract() {
        return false;
    }

    @Override
    public boolean canReceive() {
        return !jetpack().isEmpty();
    }
}
