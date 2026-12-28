package dev.gkissel.forgeweave.fabric.transfer;

import java.util.Objects;
import java.util.Optional;
import java.util.function.Predicate;

import javax.annotation.Nullable;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariantAttributes;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.tags.TagKey;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;

import dev.gkissel.forgeweave.fabric.fluid.FluidType;

/**
 * An amount of a fluid in millibuckets, a bucket being 1000. It saves in the shape NeoForge gives it
 * ({@code id}, {@code amount} and optional {@code components}), so a world opens on either loader.
 */
public final class FluidStack {
    private static final Codec<Holder<Fluid>> FLUID_CODEC = BuiltInRegistries.FLUID.holderByNameCodec().validate(
            fluid -> fluid.value() == Fluids.EMPTY
                    ? com.mojang.serialization.DataResult.error(() -> "The empty fluid is not allowed here")
                    : com.mojang.serialization.DataResult.success(fluid));
    private static final StreamCodec<RegistryFriendlyByteBuf, Holder<Fluid>> FLUID_STREAM_CODEC =
            ByteBufCodecs.holderRegistry(Registries.FLUID);

    public static final Codec<FluidStack> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            FLUID_CODEC.fieldOf("id").forGetter(FluidStack::typeHolder),
            ExtraCodecs.POSITIVE_INT.fieldOf("amount").forGetter(FluidStack::getAmount),
            DataComponentPatch.CODEC.optionalFieldOf("components", DataComponentPatch.EMPTY)
                    .forGetter(FluidStack::getComponentsPatch))
            .apply(instance, FluidStack::new));

    /** {@link #CODEC}, with {@code {}} for {@link #EMPTY}. */
    public static final Codec<FluidStack> OPTIONAL_CODEC = ExtraCodecs.optionalEmptyMap(CODEC)
            .xmap(stack -> stack.orElse(FluidStack.EMPTY), stack -> stack.isEmpty() ? Optional.empty() : Optional.of(stack));

    public static final StreamCodec<RegistryFriendlyByteBuf, FluidStack> OPTIONAL_STREAM_CODEC = StreamCodec.of(
            (buffer, stack) -> {
                buffer.writeVarInt(stack.getAmount());
                if (!stack.isEmpty()) {
                    FLUID_STREAM_CODEC.encode(buffer, stack.typeHolder());
                    DataComponentPatch.STREAM_CODEC.encode(buffer, stack.components);
                }
            },
            buffer -> {
                int amount = buffer.readVarInt();
                return amount <= 0 ? FluidStack.EMPTY : new FluidStack(FLUID_STREAM_CODEC.decode(buffer), amount,
                        DataComponentPatch.STREAM_CODEC.decode(buffer));
            });

    public static final StreamCodec<RegistryFriendlyByteBuf, FluidStack> STREAM_CODEC = OPTIONAL_STREAM_CODEC.map(
            FluidStack::orThrow, FluidStack::orThrow);

    public static final FluidStack EMPTY = new FluidStack(Fluids.EMPTY, 0);

    private final Holder<Fluid> fluid;
    private final DataComponentPatch components;
    private int amount;

    public FluidStack(Holder<Fluid> fluid, int amount, DataComponentPatch components) {
        this.fluid = fluid;
        this.amount = amount;
        this.components = components;
    }

    public FluidStack(Holder<Fluid> fluid, int amount) {
        this(fluid, amount, DataComponentPatch.EMPTY);
    }

    public FluidStack(Fluid fluid, int amount) {
        this(fluid.builtInRegistryHolder(), amount);
    }

    private static FluidStack orThrow(FluidStack stack) {
        if (stack.isEmpty()) {
            throw new IllegalStateException("An empty fluid stack is not allowed here");
        }
        return stack;
    }

    public boolean isEmpty() {
        return amount <= 0 || fluid.value() == Fluids.EMPTY;
    }

    public Fluid getFluid() {
        return isEmpty() ? Fluids.EMPTY : fluid.value();
    }

    public FluidType getFluidType() {
        return getFluid().getFluidType();
    }

    public Holder<Fluid> typeHolder() {
        return getFluid().builtInRegistryHolder();
    }

    public Holder<Fluid> getFluidHolder() {
        return typeHolder();
    }

    public int getAmount() {
        return isEmpty() ? 0 : amount;
    }

    public void setAmount(int amount) {
        if (this == EMPTY) {
            throw new IllegalStateException("The shared empty stack cannot change");
        }
        this.amount = amount;
    }

    public void grow(int more) {
        setAmount(amount + more);
    }

    public void shrink(int less) {
        setAmount(amount - less);
    }

    public void limitSize(int most) {
        if (!isEmpty() && amount > most) {
            setAmount(most);
        }
    }

    /** Takes up to {@code most} out of this stack. */
    public FluidStack split(int most) {
        FluidStack taken = copyWithAmount(Math.min(most, getAmount()));
        if (!taken.isEmpty()) {
            shrink(taken.amount);
        }
        return taken;
    }

    public FluidStack copy() {
        return copyWithAmount(amount);
    }

    public FluidStack copyWithAmount(int amount) {
        return isEmpty() || amount <= 0 ? EMPTY : new FluidStack(fluid, amount, components);
    }

    public boolean is(Fluid other) {
        return getFluid() == other;
    }

    public boolean is(TagKey<Fluid> tag) {
        return typeHolder().is(tag);
    }

    public boolean is(Holder<Fluid> other) {
        return getFluid() == other.value();
    }

    public boolean is(Predicate<Holder<Fluid>> test) {
        return test.test(typeHolder());
    }

    public DataComponentPatch getComponentsPatch() {
        return isEmpty() ? DataComponentPatch.EMPTY : components;
    }

    @Nullable
    public <D> D get(DataComponentType<? extends D> type) {
        return components.get(getFluid().builtInRegistryHolder().components(), type);
    }

    public Component getHoverName() {
        return FluidVariantAttributes.getName(FluidVariant.of(getFluid(), getComponentsPatch()));
    }

    public static boolean isSameFluid(FluidStack first, FluidStack second) {
        return first.getFluid() == second.getFluid();
    }

    public static boolean isSameFluidSameComponents(FluidStack first, FluidStack second) {
        return isSameFluid(first, second)
                && (first.isEmpty() && second.isEmpty() || Objects.equals(first.components, second.components));
    }

    public static boolean matches(FluidStack first, FluidStack second) {
        return first == second
                || first.getAmount() == second.getAmount() && isSameFluidSameComponents(first, second);
    }

    public static int hashFluidAndComponents(FluidStack stack) {
        return 31 * stack.getFluid().hashCode() + stack.getComponentsPatch().hashCode();
    }

    @Override
    public String toString() {
        return getAmount() + " " + typeHolder().getRegisteredName();
    }
}
