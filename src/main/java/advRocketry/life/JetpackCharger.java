package advRocketry.life;

import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.transfer.access.ItemAccess;
import net.neoforged.neoforge.transfer.energy.EnergyHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;

record JetpackCharger(ItemAccess access) implements EnergyHandler {
    private JetpackEnergy stored() {
        return new JetpackEnergy(access.getResource().toStack());
    }

    @Override
    public long getAmountAsLong() {
        return stored().getEnergyStored();
    }

    @Override
    public long getCapacityAsLong() {
        return stored().getMaxEnergyStored();
    }

    @Override
    public int insert(int amount, TransactionContext transaction) {
        if (amount <= 0 || access.getAmount() != 1) return 0;
        ItemStack changed = access.getResource().toStack();
        int received = new JetpackEnergy(changed).receiveEnergy(amount, false);
        return received > 0 && access.exchange(ItemResource.of(changed), 1, transaction) == 1 ? received : 0;
    }

    @Override
    public int extract(int amount, TransactionContext transaction) {
        return 0;
    }
}
