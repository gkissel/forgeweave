package dev.gkissel.forgeweave.fabric.transfer;

import com.mojang.serialization.Codec;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.level.material.Fluid;

/** The fluid an item holds, as a data component: a {@link FluidStack} compared by value. */
public final class SimpleFluidContent {
    public static final SimpleFluidContent EMPTY = new SimpleFluidContent(FluidStack.EMPTY);
    public static final Codec<SimpleFluidContent> CODEC =
            FluidStack.OPTIONAL_CODEC.xmap(SimpleFluidContent::new, content -> content.stack);
    public static final StreamCodec<RegistryFriendlyByteBuf, SimpleFluidContent> STREAM_CODEC =
            FluidStack.OPTIONAL_STREAM_CODEC.map(SimpleFluidContent::new, content -> content.stack);

    private final FluidStack stack;

    private SimpleFluidContent(FluidStack stack) {
        this.stack = stack;
    }

    public static SimpleFluidContent copyOf(FluidStack stack) {
        return stack.isEmpty() ? EMPTY : new SimpleFluidContent(stack.copy());
    }

    public FluidStack copy() {
        return stack.copy();
    }

    public boolean isEmpty() {
        return stack.isEmpty();
    }

    public Fluid getFluid() {
        return stack.getFluid();
    }

    public int getAmount() {
        return stack.getAmount();
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof SimpleFluidContent that && FluidStack.matches(stack, that.stack);
    }

    @Override
    public int hashCode() {
        return 31 * FluidStack.hashFluidAndComponents(stack) + stack.getAmount();
    }
}
