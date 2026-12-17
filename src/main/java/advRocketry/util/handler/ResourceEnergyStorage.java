package advRocketry.util.handler;

import net.neoforged.neoforge.transfer.energy.EnergyHandler;
import net.neoforged.neoforge.transfer.transaction.Transaction;

final class ResourceEnergyStorage implements IEnergyStorage {
    private final EnergyHandler handler;

    ResourceEnergyStorage(EnergyHandler handler) {
        this.handler = handler;
    }

    @Override
    public int receiveEnergy(int toReceive, boolean simulate) {
        if (toReceive <= 0) return 0;
        try (var transaction = Transaction.openRoot()) {
            int inserted = handler.insert(toReceive, transaction);
            if (!simulate) transaction.commit();
            return inserted;
        }
    }

    @Override
    public int extractEnergy(int toExtract, boolean simulate) {
        if (toExtract <= 0) return 0;
        try (var transaction = Transaction.openRoot()) {
            int extracted = handler.extract(toExtract, transaction);
            if (!simulate) transaction.commit();
            return extracted;
        }
    }

    @Override
    public int getEnergyStored() {
        return handler.getAmountAsInt();
    }

    @Override
    public int getMaxEnergyStored() {
        return handler.getCapacityAsInt();
    }

    @Override
    public boolean canExtract() {
        return handler.getCapacityAsLong() > 0;
    }

    @Override
    public boolean canReceive() {
        return handler.getCapacityAsLong() > 0;
    }
}
