package dev.gkissel.forgeweave.fabric.transfer;

import java.util.function.Function;

import javax.annotation.Nullable;

import net.fabricmc.fabric.api.lookup.v1.block.BlockApiLookup;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;

/** Something a block offers its neighbours on a side, answered through a Fabric lookup. */
public final class BlockCapability<T, C> {
    /** The lookup and the two directions across it. The Fabric type stays in here. */
    private record Route<T, A, C>(BlockApiLookup<A, C> lookup, Function<A, T> in, Function<T, A> out) {
        @Nullable
        T find(Level level, BlockPos pos, @Nullable C side) {
            A found = lookup.find(level, pos, side);
            return found == null ? null : in.apply(found);
        }

        <B extends BlockEntity> void register(BlockEntityType<B> type, Provider<? super B, C, ? extends T> provider) {
            lookup.registerForBlockEntity((blockEntity, side) -> {
                T offered = provider.get(blockEntity, side);
                return offered == null ? null : out.apply(offered);
            }, type);
        }
    }

    /** What a block entity offers on a side, or {@code null}. */
    @FunctionalInterface
    public interface Provider<B, C, T> {
        @Nullable
        T get(B blockEntity, @Nullable C side);
    }

    private final Route<T, ?, C> route;

    <A> BlockCapability(BlockApiLookup<A, C> lookup, Function<A, T> in, Function<T, A> out) {
        route = new Route<>(lookup, in, out);
    }

    @Nullable
    public T find(Level level, BlockPos pos, @Nullable C side) {
        return route.find(level, pos, side);
    }

    <B extends BlockEntity> void register(BlockEntityType<B> type, Provider<? super B, C, ? extends T> provider) {
        route.register(type, provider);
    }
}
