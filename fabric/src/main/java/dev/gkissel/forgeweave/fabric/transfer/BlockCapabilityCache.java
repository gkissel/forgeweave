package dev.gkissel.forgeweave.fabric.transfer;

import java.util.function.BooleanSupplier;

import javax.annotation.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;

/**
 * What a neighbour offers. Fabric does not say when a neighbour's offer goes away, so this looks each time
 * it is asked, and tells its owner when the answer is not the last one.
 */
public final class BlockCapabilityCache<T, C> {
    private final BlockCapability<T, C> capability;
    private final ServerLevel level;
    private final BlockPos pos;
    @Nullable
    private final C side;
    private final BooleanSupplier isValid;
    private final Runnable onChange;
    private boolean asked;
    private boolean offered;

    private BlockCapabilityCache(BlockCapability<T, C> capability, ServerLevel level, BlockPos pos, @Nullable C side,
            BooleanSupplier isValid, Runnable onChange) {
        this.capability = capability;
        this.level = level;
        this.pos = pos.immutable();
        this.side = side;
        this.isValid = isValid;
        this.onChange = onChange;
    }

    public static <T, C> BlockCapabilityCache<T, C> create(BlockCapability<T, C> capability, ServerLevel level, BlockPos pos,
            @Nullable C side, BooleanSupplier isValid, Runnable onChange) {
        return new BlockCapabilityCache<>(capability, level, pos, side, isValid, onChange);
    }

    public static <T, C> BlockCapabilityCache<T, C> create(BlockCapability<T, C> capability, ServerLevel level, BlockPos pos,
            @Nullable C side) {
        return create(capability, level, pos, side, () -> true, () -> {});
    }

    @Nullable
    public T getCapability() {
        T found = level.isLoaded(pos) ? capability.find(level, pos, side) : null;
        boolean changed = asked && offered != (found != null);
        asked = true;
        offered = found != null;
        if (changed && isValid.getAsBoolean()) {
            onChange.run();
        }
        return found;
    }
}
