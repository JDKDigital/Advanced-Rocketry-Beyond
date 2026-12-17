package advRocketry.util.handler;

import java.util.Objects;
import net.neoforged.neoforge.transfer.energy.EnergyHandler;

public interface IEnergyStorage {
    static IEnergyStorage of(EnergyHandler handler) {
        return new ResourceEnergyStorage(Objects.requireNonNull(handler, "handler"));
    }

    int receiveEnergy(int toReceive, boolean simulate);

    int extractEnergy(int toExtract, boolean simulate);

    int getEnergyStored();

    int getMaxEnergyStored();

    boolean canExtract();

    boolean canReceive();
}
