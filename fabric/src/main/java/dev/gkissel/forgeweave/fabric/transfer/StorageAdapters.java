package dev.gkissel.forgeweave.fabric.transfer;

import java.util.ArrayList;
import java.util.List;

import javax.annotation.Nullable;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.material.Fluid;

import net.fabricmc.fabric.api.transfer.v1.fluid.FluidConstants;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.SlottedStorage;
import net.fabricmc.fabric.api.transfer.v1.storage.Storage;
import net.fabricmc.fabric.api.transfer.v1.storage.StorageView;
import net.fabricmc.fabric.api.transfer.v1.storage.base.SingleSlotStorage;

/**
 * The border with other mods: our stores as Fabric storages, and theirs as ours. An adapter handed back
 * across the border comes off again, so our own blocks always talk to each other directly.
 */
public final class StorageAdapters {
    /** How many droplets Fabric counts to one of our millibuckets, by volume. */
    public static final long DROPLETS_PER_MB = FluidConstants.BUCKET / 1000;
    /** What a bucket of {@link #INGOT_METALS} is worth to other mods: 1000 mB at 144 mB to the ingot. */
    static final long METAL_BUCKET = FluidConstants.INGOT * 1000 / 144;
    /**
     * Molten metals, which cross by the ingot instead of by volume: 144 mB here, a ninth of a bucket there.
     * By volume an ingot melted here would be worth almost 1.3 ingots in another mod's caster.
     */
    static final TagKey<Fluid> INGOT_METALS = TagKey.create(Registries.FLUID,
            Identifier.fromNamespaceAndPath("forgeweave", "ingot_metals"));

    /** Turns one side's idea of a thing and its amount into the other's. */
    private interface Kind<R extends Resource, V> {
        V variant(R resource);

        R resource(V variant);

        /** The smallest amount that is whole on both sides, in our units. */
        default int step(V variant) {
            return 1;
        }

        /** The same amount in Fabric's units. */
        default long theirStep(V variant) {
            return 1;
        }

        default long theirs(V variant, long ours) {
            return ours / step(variant) * theirStep(variant);
        }

        default long ours(V variant, long theirs) {
            return theirs / theirStep(variant) * step(variant);
        }
    }

    private static final Kind<ItemResource, ItemVariant> ITEMS = new Kind<>() {
        @Override
        public ItemVariant variant(ItemResource resource) {
            return ItemVariant.of(resource.toStack());
        }

        @Override
        public ItemResource resource(ItemVariant variant) {
            return ItemResource.of(variant.toStack());
        }
    };

    private static final Kind<FluidResource, FluidVariant> FLUIDS = new Kind<>() {
        @Override
        public FluidVariant variant(FluidResource resource) {
            return resource.variant();
        }

        @Override
        public FluidResource resource(FluidVariant variant) {
            return FluidResource.of(variant);
        }

        @Override
        public int step(FluidVariant variant) {
            return isIngotMetal(variant) ? 2 : 1;
        }

        @Override
        public long theirStep(FluidVariant variant) {
            return isIngotMetal(variant) ? 2 * FluidConstants.INGOT / 144 : DROPLETS_PER_MB;
        }
    };

    static boolean isIngotMetal(FluidVariant variant) {
        return variant.getFluid().builtInRegistryHolder().is(INGOT_METALS);
    }

    @Nullable
    public static Storage<ItemVariant> itemStorage(@Nullable ResourceHandler<ItemResource> handler) {
        return toFabric(handler, ITEMS);
    }

    @Nullable
    public static Storage<FluidVariant> fluidStorage(@Nullable ResourceHandler<FluidResource> handler) {
        return toFabric(handler, FLUIDS);
    }

    @Nullable
    public static ResourceHandler<ItemResource> itemHandler(@Nullable Storage<ItemVariant> storage) {
        return fromFabric(storage, ITEMS);
    }

    @Nullable
    public static ResourceHandler<FluidResource> fluidHandler(@Nullable Storage<FluidVariant> storage) {
        return fromFabric(storage, FLUIDS);
    }

    /** One slot of an item store, for Fabric's item contexts. */
    static SingleSlotStorage<ItemVariant> itemSlot(ResourceHandler<ItemResource> handler, int index) {
        return new Slot<>(handler, index, ITEMS);
    }

    @Nullable
    @SuppressWarnings("unchecked")
    private static <R extends Resource, V> Storage<V> toFabric(@Nullable ResourceHandler<R> handler, Kind<R, V> kind) {
        if (handler == null) {
            return null;
        }
        return handler instanceof Theirs<?, ?> theirs ? (Storage<V>) theirs.storage : new Ours<>(handler, kind);
    }

    @Nullable
    @SuppressWarnings("unchecked")
    private static <R extends Resource, V> ResourceHandler<R> fromFabric(@Nullable Storage<V> storage, Kind<R, V> kind) {
        if (storage == null) {
            return null;
        }
        return storage instanceof Ours<?, ?> ours ? (ResourceHandler<R>) ours.handler : new Theirs<>(storage, kind);
    }

    /** Our store, as Fabric sees it. */
    private record Ours<R extends Resource, V>(ResourceHandler<R> handler, Kind<R, V> kind) implements SlottedStorage<V> {
        @Override
        public long insert(V variant, long amount,
                net.fabricmc.fabric.api.transfer.v1.transaction.TransactionContext transaction) {
            return moveOurs(kind, variant, amount, transaction,
                    (most, inner) -> handler.insert(kind.resource(variant), most, inner));
        }

        @Override
        public long extract(V variant, long amount,
                net.fabricmc.fabric.api.transfer.v1.transaction.TransactionContext transaction) {
            return moveOurs(kind, variant, amount, transaction,
                    (most, inner) -> handler.extract(kind.resource(variant), most, inner));
        }

        @Override
        public java.util.Iterator<StorageView<V>> iterator() {
            List<StorageView<V>> views = new ArrayList<>(handler.size());
            views.addAll(getSlots());
            return views.iterator();
        }

        @Override
        public int getSlotCount() {
            return handler.size();
        }

        @Override
        public SingleSlotStorage<V> getSlot(int index) {
            return new Slot<>(handler, index, kind);
        }
    }

    /** One slot of our store, as Fabric sees it. */
    private record Slot<R extends Resource, V>(ResourceHandler<R> handler, int index, Kind<R, V> kind)
            implements SingleSlotStorage<V> {
        @Override
        public long insert(V variant, long amount,
                net.fabricmc.fabric.api.transfer.v1.transaction.TransactionContext transaction) {
            return moveOurs(kind, variant, amount, transaction,
                    (most, inner) -> handler.insert(index, kind.resource(variant), most, inner));
        }

        @Override
        public long extract(V variant, long amount,
                net.fabricmc.fabric.api.transfer.v1.transaction.TransactionContext transaction) {
            return moveOurs(kind, variant, amount, transaction,
                    (most, inner) -> handler.extract(index, kind.resource(variant), most, inner));
        }

        @Override
        public boolean isResourceBlank() {
            return handler.getResource(index).isEmpty();
        }

        @Override
        public V getResource() {
            return kind.variant(handler.getResource(index));
        }

        @Override
        public long getAmount() {
            return kind.theirs(getResource(), handler.getAmountAsLong(index));
        }

        @Override
        public long getCapacity() {
            return kind.theirs(getResource(), handler.getCapacityAsLong(index, handler.getResource(index)));
        }
    }

    private interface OurMove {
        int run(int most, TransactionContext transaction);
    }

    /** Moves up to {@code theirs} in or out of our store, in an amount that is whole on both sides. */
    private static <R extends Resource, V> long moveOurs(Kind<R, V> kind, V variant, long theirs,
            net.fabricmc.fabric.api.transfer.v1.transaction.TransactionContext transaction, OurMove move) {
        int step = kind.step(variant);
        int most = (int) Math.min(Integer.MAX_VALUE / step * step, kind.ours(variant, theirs));
        while (most > 0) {
            try (var attempt = transaction.openNested()) {
                int moved = move.run(most, TransactionContext.of(attempt));
                if (moved % step == 0) {
                    attempt.commit();
                    return kind.theirs(variant, moved);
                }
                most = moved - moved % step;
            }
        }
        return 0;
    }

    /**
     * Another mod's store, as we see it. A storage without numbered slots has one index per view, and all
     * of its insertion goes through index 0. Fluid in amounts too small to be whole here stays where it is.
     */
    private static final class Theirs<R extends Resource, V> implements ResourceHandler<R> {
        private final Storage<V> storage;
        private final Kind<R, V> kind;

        Theirs(Storage<V> storage, Kind<R, V> kind) {
            this.storage = storage;
            this.kind = kind;
        }

        private List<? extends StorageView<V>> views() {
            if (storage instanceof SlottedStorage<V> slotted) {
                return slotted.getSlots();
            }
            List<StorageView<V>> views = new ArrayList<>();
            storage.forEach(views::add);
            return views;
        }

        @Override
        public int size() {
            return storage instanceof SlottedStorage<V> slotted ? slotted.getSlotCount() : Math.max(1, views().size());
        }

        @Nullable
        private StorageView<V> view(int index) {
            if (storage instanceof SlottedStorage<V> slotted) {
                return slotted.getSlot(index);
            }
            List<? extends StorageView<V>> views = views();
            return index < views.size() ? views.get(index) : null;
        }

        @Override
        public R getResource(int index) {
            StorageView<V> view = view(index);
            return view == null ? kind.resource(blank()) : kind.resource(view.getResource());
        }

        @SuppressWarnings("unchecked")
        private V blank() {
            return (V) (kind == ITEMS ? ItemVariant.blank() : FluidVariant.blank());
        }

        @Override
        public long getAmountAsLong(int index) {
            StorageView<V> view = view(index);
            return view == null ? 0 : kind.ours(view.getResource(), view.getAmount());
        }

        @Override
        public long getCapacityAsLong(int index, R resource) {
            StorageView<V> view = view(index);
            return view == null ? 0 : kind.ours(resource.isEmpty() ? view.getResource() : kind.variant(resource), view.getCapacity());
        }

        @Override
        public boolean isValid(int index, R resource) {
            return storage.supportsInsertion();
        }

        @Override
        public int insert(int index, R resource, int amount, TransactionContext transaction) {
            if (storage instanceof SlottedStorage<V> slotted) {
                return whole(resource, amount, transaction, (most, inner) -> slotted.getSlot(index).insert(kind.variant(resource), most, inner));
            }
            return index == 0 ? insert(resource, amount, transaction) : 0;
        }

        @Override
        public int insert(R resource, int amount, TransactionContext transaction) {
            return whole(resource, amount, transaction, (most, inner) -> storage.insert(kind.variant(resource), most, inner));
        }

        @Override
        public int extract(int index, R resource, int amount, TransactionContext transaction) {
            StorageView<V> view = view(index);
            return view == null ? 0
                    : whole(resource, amount, transaction, (most, inner) -> view.extract(kind.variant(resource), most, inner));
        }

        @Override
        public int extract(R resource, int amount, TransactionContext transaction) {
            return whole(resource, amount, transaction, (most, inner) -> storage.extract(kind.variant(resource), most, inner));
        }

        private interface Move {
            long run(long most, net.fabricmc.fabric.api.transfer.v1.transaction.TransactionContext transaction);
        }

        /** Runs a move so that what it moves is a whole number of our units. */
        private int whole(R resource, int amount, TransactionContext transaction, Move move) {
            if (amount <= 0) {
                return 0;
            }
            V variant = kind.variant(resource);
            long step = kind.theirStep(variant);
            long most = kind.theirs(variant, amount);
            while (most > 0) {
                try (var attempt = transaction.fabric().openNested()) {
                    long moved = move.run(most, attempt);
                    if (moved % step == 0) {
                        attempt.commit();
                        return (int) kind.ours(variant, moved);
                    }
                    most = moved - moved % step;
                }
            }
            return 0;
        }
    }

    private StorageAdapters() {}
}
