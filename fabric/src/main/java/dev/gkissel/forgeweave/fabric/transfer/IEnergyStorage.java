package dev.gkissel.forgeweave.fabric.transfer;

/** An energy buffer. */
public interface IEnergyStorage {
    /** Puts energy in and says how much went in. */
    int receiveEnergy(int toReceive, boolean simulate);

    /** Takes energy out and says how much came out. */
    int extractEnergy(int toExtract, boolean simulate);

    int getEnergyStored();

    int getMaxEnergyStored();

    boolean canExtract();

    boolean canReceive();
}
