package dev.gkissel.forgeweave.fabric.transfer;

import java.util.ArrayList;
import java.util.List;

import javax.annotation.Nullable;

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
    /** How many droplets Fabric counts to one of our millibuckets. */
    public static final long DROPLETS_PER_MB = FluidConstants.BUCKET / 1000;

    /** Turns one side's idea of a thing and its amount into the other's. */
    private interface Kind<R extends Resource, V> {
        V variant(R resource);

        R resource(V variant);

        /** Fabric's units in one of ours. */
        long unit();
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

        @Override
        public long unit() {
            return 1;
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
        public long unit() {
            return DROPLETS_PER_MB;
        }
    };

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
            int ours = whole(amount, kind);
            return ours == 0 ? 0 : kind.unit() * handler.insert(kind.resource(variant), ours, TransactionContext.of(transaction));
        }

        @Override
        public long extract(V variant, long amount,
                net.fabricmc.fabric.api.transfer.v1.transaction.TransactionContext transaction) {
            int ours = whole(amount, kind);
            return ours == 0 ? 0 : kind.unit() * handler.extract(kind.resource(variant), ours, TransactionContext.of(transaction));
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
            int ours = whole(amount, kind);
            return ours == 0 ? 0
                    : kind.unit() * handler.insert(index, kind.resource(variant), ours, TransactionContext.of(transaction));
        }

        @Override
        public long extract(V variant, long amount,
                net.fabricmc.fabric.api.transfer.v1.transaction.TransactionContext transaction) {
            int ours = whole(amount, kind);
            return ours == 0 ? 0
                    : kind.unit() * handler.extract(index, kind.resource(variant), ours, TransactionContext.of(transaction));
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
            return kind.unit() * handler.getAmountAsLong(index);
        }

        @Override
        public long getCapacity() {
            return kind.unit() * handler.getCapacityAsLong(index, handler.getResource(index));
        }
    }

    private static int whole(long amount, Kind<?, ?> kind) {
        return (int) Math.min(Integer.MAX_VALUE, amount / kind.unit());
    }

    /**
     * Another mod's store, as we see it. A storage without numbered slots has one index per view, and all
     * of its insertion goes through index 0. Fluid in amounts smaller than a millibucket stays where it is.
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
            return view == null ? 0 : view.getAmount() / kind.unit();
        }

        @Override
        public long getCapacityAsLong(int index, R resource) {
            StorageView<V> view = view(index);
            return view == null ? 0 : view.getCapacity() / kind.unit();
        }

        @Override
        public boolean isValid(int index, R resource) {
            return storage.supportsInsertion();
        }

        @Override
        public int insert(int index, R resource, int amount, TransactionContext transaction) {
            if (storage instanceof SlottedStorage<V> slotted) {
                return whole(amount, transaction, (most, inner) -> slotted.getSlot(index).insert(kind.variant(resource), most, inner));
            }
            return index == 0 ? insert(resource, amount, transaction) : 0;
        }

        @Override
        public int insert(R resource, int amount, TransactionContext transaction) {
            return whole(amount, transaction, (most, inner) -> storage.insert(kind.variant(resource), most, inner));
        }

        @Override
        public int extract(int index, R resource, int amount, TransactionContext transaction) {
            StorageView<V> view = view(index);
            return view == null ? 0
                    : whole(amount, transaction, (most, inner) -> view.extract(kind.variant(resource), most, inner));
        }

        @Override
        public int extract(R resource, int amount, TransactionContext transaction) {
            return whole(amount, transaction, (most, inner) -> storage.extract(kind.variant(resource), most, inner));
        }

        private interface Move {
            long run(long most, net.fabricmc.fabric.api.transfer.v1.transaction.TransactionContext transaction);
        }

        /** Runs a move so that what it moves is a whole number of our units. */
        private int whole(int amount, TransactionContext transaction, Move move) {
            if (amount <= 0) {
                return 0;
            }
            long most = amount * kind.unit();
            while (most > 0) {
                try (var attempt = transaction.fabric().openNested()) {
                    long moved = move.run(most, attempt);
                    if (moved % kind.unit() == 0) {
                        attempt.commit();
                        return (int) (moved / kind.unit());
                    }
                    most = moved - moved % kind.unit();
                }
            }
            return 0;
        }
    }

    private StorageAdapters() {}
}
