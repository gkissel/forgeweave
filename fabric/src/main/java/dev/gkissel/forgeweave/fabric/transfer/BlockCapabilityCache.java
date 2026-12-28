package dev.gkissel.forgeweave.fabric.transfer;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.function.BooleanSupplier;

import javax.annotation.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;

/**
 * What a neighbour offers. Fabric does not say when a neighbour's offer goes away, so this looks each time
 * it is asked. It tells its owner when the answer is not the last one, and when the neighbour is one of our
 * own blocks and says that its offer changed.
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

    /** Who asked about each place, for {@link #invalidate}. */
    private static final Map<Level, Map<BlockPos, Set<BlockCapabilityCache<?, ?>>>> ASKING = new WeakHashMap<>();

    /** The block at {@code pos} offers something else now. */
    public static void invalidate(Level level, BlockPos pos) {
        Map<BlockPos, Set<BlockCapabilityCache<?, ?>>> places = ASKING.get(level);
        Set<BlockCapabilityCache<?, ?>> asking = places == null ? null : places.remove(pos);
        if (asking != null) {
            for (BlockCapabilityCache<?, ?> cache : List.copyOf(asking)) {
                cache.asked = false;
                if (cache.isValid.getAsBoolean()) {
                    cache.onChange.run();
                }
            }
        }
    }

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
        if (!asked) {
            ASKING.computeIfAbsent(level, key -> new HashMap<>())
                    .computeIfAbsent(pos, key -> Collections.newSetFromMap(new WeakHashMap<>())).add(this);
        }
        asked = true;
        offered = found != null;
        if (changed && isValid.getAsBoolean()) {
            onChange.run();
        }
        return found;
    }
}
