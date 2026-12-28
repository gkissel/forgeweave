package dev.gkissel.forgeweave.fabric.transfer;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

import net.fabricmc.fabric.api.transfer.v1.context.ContainerItemContext;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidConstants;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidStorage;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.fabricmc.fabric.api.transfer.v1.item.InventoryStorage;
import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.fabricmc.fabric.api.transfer.v1.item.base.SingleStackStorage;
import net.fabricmc.fabric.api.transfer.v1.storage.SlottedStorage;
import net.fabricmc.fabric.api.transfer.v1.storage.Storage;
import net.fabricmc.fabric.api.transfer.v1.storage.StorageView;
import net.fabricmc.fabric.api.transfer.v1.storage.base.SingleSlotStorage;
import net.fabricmc.fabric.api.transfer.v1.transaction.TransactionContext;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;

import javax.annotation.Nullable;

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
            ResourceLocation.fromNamespaceAndPath("forgeweave", "ingot_metals"));

    static boolean isIngotMetal(FluidVariant variant) {
        return variant.getFluid().builtInRegistryHolder().is(INGOT_METALS);
    }

    /** The smallest number of millibuckets that is a whole number of droplets too. */
    static int step(FluidVariant variant) {
        return isIngotMetal(variant) ? 2 : 1;
    }

    /** What {@link #step} is in droplets. */
    private static long theirStep(FluidVariant variant) {
        return isIngotMetal(variant) ? 2 * FluidConstants.INGOT / 144 : DROPLETS_PER_MB;
    }

    static long toDroplets(FluidVariant variant, long millibuckets) {
        return millibuckets / step(variant) * theirStep(variant);
    }

    static long toMillibuckets(FluidVariant variant, long droplets) {
        return droplets / theirStep(variant) * step(variant);
    }

    static FluidVariant variant(FluidStack stack) {
        return stack.isEmpty() ? FluidVariant.blank() : FluidVariant.of(stack.getFluid(), stack.getComponentsPatch());
    }

    static FluidStack stack(FluidVariant variant, long millibuckets) {
        return variant.isBlank() || millibuckets <= 0 ? FluidStack.EMPTY
                : new FluidStack(variant.getFluid().builtInRegistryHolder(), (int) Math.min(Integer.MAX_VALUE, millibuckets), variant.getComponents());
    }

    @Nullable
    public static Storage<ItemVariant> itemStorage(@Nullable IItemHandler handler) {
        return handler == null ? null : handler instanceof TheirItems theirs ? theirs.storage : new OurItems(handler);
    }

    @Nullable
    public static Storage<FluidVariant> fluidStorage(@Nullable IFluidHandler handler) {
        return handler == null ? null : handler instanceof TheirFluids theirs ? theirs.storage : new OurFluids(handler);
    }

    @Nullable
    public static IItemHandler itemHandler(@Nullable Storage<ItemVariant> storage) {
        return storage == null ? null : storage instanceof OurItems ours ? ours.handler : new TheirItems(storage);
    }

    @Nullable
    public static IFluidHandler fluidHandler(@Nullable Storage<FluidVariant> storage) {
        return storage == null ? null : storage instanceof OurFluids ours ? ours.handler : new TheirFluids(storage);
    }

    /** The fluid in {@code stack}, whichever mod the item is from. Changes show in the handler's own copy of the item. */
    @Nullable
    static IFluidHandlerItem fluidInItem(ItemStack stack) {
        HeldItem held = new HeldItem(stack.copy());
        Storage<FluidVariant> storage = ContainerItemContext.ofSingleSlot(held).find(FluidStorage.ITEM);
        return storage == null ? null : new FluidInItem(storage, held);
    }

    /** Whether {@code handler} is one of the game's containers, which Fabric makes a storage of by itself. */
    static boolean isContainer(@Nullable IItemHandler handler) {
        return handler instanceof TheirItems theirs && theirs.storage instanceof InventoryStorage;
    }

    /** Whether the slot numbers of {@code handler} mean nothing for putting things in. */
    static boolean isWithoutSlots(IItemHandler handler) {
        return handler instanceof TheirItems theirs && !(theirs.storage instanceof SlottedStorage<ItemVariant>);
    }

    /** Our item store, as Fabric sees it. */
    private record OurItems(IItemHandler handler) implements SlottedStorage<ItemVariant> {
        @Override
        public long insert(ItemVariant variant, long amount, TransactionContext transaction) {
            ItemMoves moves = ItemMoves.of(handler, transaction);
            long moved = 0;
            for (int slot = 0; slot < handler.getSlots() && moved < amount; slot++) {
                moved += moves.insert(slot, variant, amount - moved, transaction);
            }
            return moved;
        }

        @Override
        public long extract(ItemVariant variant, long amount, TransactionContext transaction) {
            ItemMoves moves = ItemMoves.of(handler, transaction);
            long moved = 0;
            for (int slot = 0; slot < handler.getSlots() && moved < amount; slot++) {
                moved += moves.extract(slot, variant, amount - moved, transaction);
            }
            return moved;
        }

        @Override
        public Iterator<StorageView<ItemVariant>> iterator() {
            List<StorageView<ItemVariant>> views = new ArrayList<>(handler.getSlots());
            views.addAll(getSlots());
            return views.iterator();
        }

        @Override
        public int getSlotCount() {
            return handler.getSlots();
        }

        @Override
        public SingleSlotStorage<ItemVariant> getSlot(int slot) {
            return new OurSlot(handler, slot);
        }
    }

    private record OurSlot(IItemHandler handler, int slot) implements SingleSlotStorage<ItemVariant> {
        @Override
        public long insert(ItemVariant variant, long amount, TransactionContext transaction) {
            return ItemMoves.of(handler, transaction).insert(slot, variant, amount, transaction);
        }

        @Override
        public long extract(ItemVariant variant, long amount, TransactionContext transaction) {
            return ItemMoves.of(handler, transaction).extract(slot, variant, amount, transaction);
        }

        @Override
        public boolean isResourceBlank() {
            return ItemMoves.held(handler, slot).isEmpty();
        }

        @Override
        public ItemVariant getResource() {
            return ItemVariant.of(ItemMoves.held(handler, slot));
        }

        @Override
        public long getAmount() {
            return ItemMoves.held(handler, slot).getCount();
        }

        @Override
        public long getCapacity() {
            ItemStack held = ItemMoves.held(handler, slot);
            return held.isEmpty() ? handler.getSlotLimit(slot) : Math.min(handler.getSlotLimit(slot), held.getMaxStackSize());
        }
    }

    /** Our fluid store, as Fabric sees it. Which tank a fluid goes to is up to the store. */
    private record OurFluids(IFluidHandler handler) implements Storage<FluidVariant> {
        @Override
        public long insert(FluidVariant variant, long droplets, TransactionContext transaction) {
            return FluidMoves.of(handler, transaction).fill(variant, droplets, transaction);
        }

        @Override
        public long extract(FluidVariant variant, long droplets, TransactionContext transaction) {
            return FluidMoves.of(handler, transaction).drain(variant, droplets, transaction);
        }

        @Override
        public Iterator<StorageView<FluidVariant>> iterator() {
            List<StorageView<FluidVariant>> views = new ArrayList<>(handler.getTanks());
            for (int tank = 0; tank < handler.getTanks(); tank++) {
                views.add(new OurTank(handler, tank));
            }
            return views.iterator();
        }
    }

    private record OurTank(IFluidHandler handler, int tank) implements StorageView<FluidVariant> {
        @Override
        public long extract(FluidVariant variant, long droplets, TransactionContext transaction) {
            return getResource().equals(variant) ? FluidMoves.of(handler, transaction).drain(variant, droplets, transaction) : 0;
        }

        @Override
        public boolean isResourceBlank() {
            return FluidMoves.held(handler, tank).isEmpty();
        }

        @Override
        public FluidVariant getResource() {
            return variant(FluidMoves.held(handler, tank));
        }

        @Override
        public long getAmount() {
            FluidStack held = FluidMoves.held(handler, tank);
            return toDroplets(variant(held), held.getAmount());
        }

        @Override
        public long getCapacity() {
            return toDroplets(getResource(), handler.getTankCapacity(tank));
        }
    }

    /**
     * Another mod's item store, as we see it. A storage without numbered slots has one slot per view, and all of
     * what goes in goes through slot 0.
     */
    private static final class TheirItems implements IItemHandler {
        private final Storage<ItemVariant> storage;

        TheirItems(Storage<ItemVariant> storage) {
            this.storage = storage;
        }

        @Override
        public int getSlots() {
            return storage instanceof SlottedStorage<ItemVariant> slotted ? slotted.getSlotCount() : Math.max(1, views(storage).size());
        }

        @Nullable
        private StorageView<ItemVariant> view(int slot) {
            return StorageAdapters.view(storage, slot);
        }

        @Override
        public ItemStack getStackInSlot(int slot) {
            StorageView<ItemVariant> view = view(slot);
            return view == null || view.isResourceBlank() ? ItemStack.EMPTY
                    : view.getResource().toStack((int) Math.min(Integer.MAX_VALUE, view.getAmount()));
        }

        @Override
        public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            Storage<ItemVariant> into = storage instanceof SlottedStorage<ItemVariant> slotted ? slotted.getSlot(slot)
                    : slot == 0 ? storage : null;
            if (stack.isEmpty() || into == null) {
                return stack;
            }
            int moved = (int) Transactions.run(simulate, open -> into.insert(ItemVariant.of(stack), stack.getCount(), open));
            return moved == 0 ? stack : stack.copyWithCount(stack.getCount() - moved);
        }

        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            StorageView<ItemVariant> view = view(slot);
            if (view == null || view.isResourceBlank() || amount <= 0) {
                return ItemStack.EMPTY;
            }
            ItemVariant variant = view.getResource();
            int most = Math.min(amount, variant.toStack().getMaxStackSize());
            int moved = (int) Transactions.run(simulate, open -> view.extract(variant, most, open));
            return moved == 0 ? ItemStack.EMPTY : variant.toStack(moved);
        }

        @Override
        public int getSlotLimit(int slot) {
            StorageView<ItemVariant> view = view(slot);
            return view == null ? 64 : (int) Math.min(Integer.MAX_VALUE, view.getCapacity());
        }

        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return storage.supportsInsertion();
        }
    }

    /** Another mod's fluid store, as we see it. Fluid in amounts too small to be whole here stays where it is. */
    private static class TheirFluids implements IFluidHandler {
        private final Storage<FluidVariant> storage;

        TheirFluids(Storage<FluidVariant> storage) {
            this.storage = storage;
        }

        @Override
        public int getTanks() {
            return Math.max(1, views(storage).size());
        }

        @Override
        public FluidStack getFluidInTank(int tank) {
            StorageView<FluidVariant> view = view(storage, tank);
            return view == null ? FluidStack.EMPTY : stack(view.getResource(), toMillibuckets(view.getResource(), view.getAmount()));
        }

        @Override
        public int getTankCapacity(int tank) {
            StorageView<FluidVariant> view = view(storage, tank);
            return view == null ? 0 : (int) Math.min(Integer.MAX_VALUE, toMillibuckets(view.getResource(), view.getCapacity()));
        }

        @Override
        public boolean isFluidValid(int tank, FluidStack stack) {
            return storage.supportsInsertion();
        }

        @Override
        public int fill(FluidStack resource, FluidAction action) {
            FluidVariant variant = variant(resource);
            return resource.isEmpty() ? 0 : (int) Transactions.run(action.simulate(),
                    open -> whole(variant, resource.getAmount(), open, (most, inner) -> storage.insert(variant, most, inner)));
        }

        @Override
        public FluidStack drain(FluidStack resource, FluidAction action) {
            FluidVariant variant = variant(resource);
            return resource.isEmpty() ? FluidStack.EMPTY : stack(variant, Transactions.run(action.simulate(),
                    open -> whole(variant, resource.getAmount(), open, (most, inner) -> storage.extract(variant, most, inner))));
        }

        @Override
        public FluidStack drain(int maxDrain, FluidAction action) {
            for (StorageView<FluidVariant> view : views(storage)) {
                if (!view.isResourceBlank()) {
                    FluidStack taken = drain(stack(view.getResource(), maxDrain), action);
                    if (!taken.isEmpty()) {
                        return taken;
                    }
                }
            }
            return FluidStack.EMPTY;
        }

        private interface Move {
            long run(long most, TransactionContext transaction);
        }

        /** Runs a move so that what it moves is a whole number of our millibuckets. */
        private static long whole(FluidVariant variant, int amount, TransactionContext transaction, Move move) {
            long step = theirStep(variant);
            long most = toDroplets(variant, amount);
            while (most > 0) {
                try (var attempt = transaction.openNested()) {
                    long moved = move.run(most, attempt);
                    if (moved % step == 0) {
                        attempt.commit();
                        return toMillibuckets(variant, moved);
                    }
                    most = moved - moved % step;
                }
            }
            return 0;
        }
    }

    private static final class FluidInItem extends TheirFluids implements IFluidHandlerItem {
        private final HeldItem held;

        FluidInItem(Storage<FluidVariant> storage, HeldItem held) {
            super(storage);
            this.held = held;
        }

        @Override
        public ItemStack getContainer() {
            return held.stack;
        }
    }

    /** One stack on its own, for the item contexts of Fabric's lookups. */
    private static final class HeldItem extends SingleStackStorage {
        private ItemStack stack;

        HeldItem(ItemStack stack) {
            this.stack = stack;
        }

        @Override
        protected ItemStack getStack() {
            return stack;
        }

        @Override
        protected void setStack(ItemStack stack) {
            this.stack = stack;
        }
    }

    private static <V> List<? extends StorageView<V>> views(Storage<V> storage) {
        if (storage instanceof SlottedStorage<V> slotted) {
            return slotted.getSlots();
        }
        List<StorageView<V>> views = new ArrayList<>();
        storage.forEach(views::add);
        return views;
    }

    @Nullable
    private static <V> StorageView<V> view(Storage<V> storage, int index) {
        List<? extends StorageView<V>> views = views(storage);
        return index < views.size() ? views.get(index) : null;
    }

    private StorageAdapters() {}
}
