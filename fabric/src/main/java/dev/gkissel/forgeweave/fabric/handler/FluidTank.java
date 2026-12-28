package dev.gkissel.forgeweave.fabric.handler;

import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import dev.gkissel.forgeweave.fabric.attachment.ValueIOSerializable;
import dev.gkissel.forgeweave.fabric.transfer.FluidStack;
import java.util.function.Predicate;


/** A tank for one fluid. It saves in the shape a NeoForge world has it in. */
public class FluidTank implements IFluidHandler, ValueIOSerializable {
    private static final String FLUID = "Fluid";

    protected Predicate<FluidStack> validator;
    protected FluidStack fluid = FluidStack.EMPTY;
    protected int capacity;

    public FluidTank(int capacity) {
        this(capacity, fluid -> true);
    }

    public FluidTank(int capacity, Predicate<FluidStack> validator) {
        this.capacity = capacity;
        this.validator = validator;
    }

    protected void onContentsChanged() {}

    public FluidTank setCapacity(int capacity) {
        this.capacity = capacity;
        return this;
    }

    public int getCapacity() {
        return capacity;
    }

    public FluidStack getFluid() {
        return fluid;
    }

    public int getFluidAmount() {
        return fluid.getAmount();
    }

    public void setFluid(FluidStack stack) {
        fluid = stack;
    }

    public boolean isEmpty() {
        return fluid.isEmpty();
    }

    public int getSpace() {
        return Math.max(0, capacity - fluid.getAmount());
    }

    public boolean isFluidValid(FluidStack stack) {
        return validator.test(stack);
    }

    @Override
    public void serialize(ValueOutput output) {
        if (!fluid.isEmpty()) {
            output.store(FLUID, FluidStack.CODEC, fluid);
        }
    }

    @Override
    public void deserialize(ValueInput input) {
        fluid = input.read(FLUID, FluidStack.CODEC).orElse(FluidStack.EMPTY);
    }

    @Override
    public int getTanks() {
        return 1;
    }

    @Override
    public FluidStack getFluidInTank(int tank) {
        return fluid;
    }

    @Override
    public int getTankCapacity(int tank) {
        return capacity;
    }

    @Override
    public boolean isFluidValid(int tank, FluidStack stack) {
        return isFluidValid(stack);
    }

    @Override
    public int fill(FluidStack resource, FluidAction action) {
        if (resource.isEmpty() || !isFluidValid(resource)
                || !fluid.isEmpty() && !FluidStack.isSameFluidSameComponents(fluid, resource)) {
            return 0;
        }
        int moved = Math.min(getSpace(), resource.getAmount());
        if (moved > 0 && action.execute()) {
            if (fluid.isEmpty()) {
                fluid = resource.copyWithAmount(moved);
            } else {
                fluid.grow(moved);
            }
            onContentsChanged();
        }
        return moved;
    }

    @Override
    public FluidStack drain(FluidStack resource, FluidAction action) {
        return resource.isEmpty() || !FluidStack.isSameFluidSameComponents(resource, fluid) ? FluidStack.EMPTY
                : drain(resource.getAmount(), action);
    }

    @Override
    public FluidStack drain(int maxDrain, FluidAction action) {
        int moved = Math.min(maxDrain, fluid.getAmount());
        FluidStack taken = fluid.copyWithAmount(moved);
        if (moved > 0 && action.execute()) {
            fluid.shrink(moved);
            onContentsChanged();
        }
        return taken;
    }
}
