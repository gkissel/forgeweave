package dev.gkissel.forgeweave.fabric.handler;

import dev.gkissel.forgeweave.block.TransferBridge;
import dev.gkissel.forgeweave.fabric.transfer.FluidResource;
import dev.gkissel.forgeweave.fabric.transfer.FluidStack;
import dev.gkissel.forgeweave.fabric.transfer.ResourceHandler;
import dev.gkissel.forgeweave.fabric.transfer.Transaction;

/** {@link IFluidHandler#of}. */
record StoreAsTanks(ResourceHandler<FluidResource> store) implements IFluidHandler {
    @Override
    public int getTanks() {
        return store.size();
    }

    @Override
    public FluidStack getFluidInTank(int tank) {
        return store.getResource(tank).toStack(store.getAmountAsInt(tank));
    }

    @Override
    public int getTankCapacity(int tank) {
        return store.getCapacityAsInt(tank, store.getResource(tank));
    }

    @Override
    public boolean isFluidValid(int tank, FluidStack stack) {
        return !stack.isEmpty() && store.isValid(tank, FluidResource.of(stack));
    }

    @Override
    public int fill(FluidStack resource, FluidAction action) {
        if (resource.isEmpty()) {
            return 0;
        }
        try (Transaction transaction = TransferBridge.openNested()) {
            int moved = store.insert(FluidResource.of(resource), resource.getAmount(), transaction);
            if (action.execute()) {
                transaction.commit();
            }
            return moved;
        }
    }

    @Override
    public FluidStack drain(FluidStack resource, FluidAction action) {
        if (resource.isEmpty()) {
            return FluidStack.EMPTY;
        }
        try (Transaction transaction = TransferBridge.openNested()) {
            int moved = store.extract(FluidResource.of(resource), resource.getAmount(), transaction);
            if (action.execute()) {
                transaction.commit();
            }
            return resource.copyWithAmount(moved);
        }
    }

    @Override
    public FluidStack drain(int maxDrain, FluidAction action) {
        for (int tank = 0; tank < getTanks(); tank++) {
            FluidStack held = getFluidInTank(tank);
            FluidStack moved = held.isEmpty() ? held : drain(held.copyWithAmount(maxDrain), action);
            if (!moved.isEmpty()) {
                return moved;
            }
        }
        return FluidStack.EMPTY;
    }
}
