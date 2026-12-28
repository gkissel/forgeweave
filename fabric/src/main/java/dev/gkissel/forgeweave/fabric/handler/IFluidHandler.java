package dev.gkissel.forgeweave.fabric.handler;

import dev.gkissel.forgeweave.fabric.transfer.FluidResource;
import dev.gkissel.forgeweave.fabric.transfer.FluidStack;
import dev.gkissel.forgeweave.fabric.transfer.ResourceHandler;
/** Fluid in numbered tanks, counted in millibuckets. */
public interface IFluidHandler {
    /** Whether a move happens or is only worked out. */
    enum FluidAction {
        EXECUTE,
        SIMULATE;

        public boolean execute() {
            return this == EXECUTE;
        }

        public boolean simulate() {
            return this == SIMULATE;
        }
    }

    /** A new-shape store in this shape. Each call is a transaction of its own. */
    static IFluidHandler of(ResourceHandler<FluidResource> store) {
        return new StoreAsTanks(store);
    }

    int getTanks();

    /** What the tank holds. The caller must not change it. */
    FluidStack getFluidInTank(int tank);

    int getTankCapacity(int tank);

    boolean isFluidValid(int tank, FluidStack stack);

    /** Puts fluid in and says how much went in. */
    int fill(FluidStack resource, FluidAction action);

    /** Takes out up to that much of that fluid. */
    FluidStack drain(FluidStack resource, FluidAction action);

    /** Takes out up to that much of whatever is there. */
    FluidStack drain(int maxDrain, FluidAction action);
}
