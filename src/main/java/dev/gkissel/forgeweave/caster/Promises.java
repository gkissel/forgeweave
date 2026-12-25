package dev.gkissel.forgeweave.caster;

import java.util.ArrayList;
import java.util.List;
import java.util.function.ToIntFunction;

import javax.annotation.Nullable;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;

/**
 * Which network gets how many of what. Several can order from the same Casters, through one Hub even, and
 * each waits for its own results. A Caster has one list for the casts still to come and its output another
 * for the ones that are done. A network goes by the id {@link OrderNetworks} has it under.
 */
public final class Promises {
    private static final String TAG_NETWORK = "network";
    private static final String TAG_ITEM = "item";
    private static final String TAG_COUNT = "count";

    /** @param item one of it */
    public record Promise(String network, ItemStack item, int count) {
        private boolean isFor(ItemStack stack) {
            return ItemStack.isSameItemSameComponents(item, stack);
        }

        private Promise with(int count) {
            return new Promise(network, item, count);
        }
    }

    /** Oldest first. */
    private final List<Promise> promises = new ArrayList<>();
    @Nullable
    private String latest;

    public boolean isEmpty() {
        return promises.isEmpty();
    }

    /** The network that was promised something last, or {@code null} if nothing was since the world was loaded. */
    @Nullable
    public String latest() {
        return latest;
    }

    public void add(String network, ItemStack item, int count) {
        latest = network;
        for (int index = 0; index < promises.size(); index++) {
            Promise promise = promises.get(index);
            if (promise.network().equals(network) && promise.isFor(item)) {
                promises.set(index, promise.with(promise.count() + count));
                return;
            }
        }
        promises.add(new Promise(network, item.copyWithCount(1), count));
    }

    /** How many of {@code item} belong to networks other than {@code network}. */
    public int toOthers(String network, ItemStack item) {
        return promises.stream().filter(promise -> !promise.network().equals(network) && promise.isFor(item)).mapToInt(Promise::count).sum();
    }

    /** Hands over {@code count} of {@code item}, first come first served or to {@code network} only. Returns who gets how many. */
    public List<Promise> take(ItemStack item, int count, @Nullable String network) {
        List<Promise> taken = new ArrayList<>();
        for (int index = 0; index < promises.size(); index++) {
            Promise promise = promises.get(index);
            int part = Math.min(count, promise.count());
            if (part > 0 && promise.isFor(item) && (network == null || promise.network().equals(network))) {
                taken.add(promise.with(part));
                promises.set(index, promise.with(promise.count() - part));
                count -= part;
            }
        }
        promises.removeIf(promise -> promise.count() == 0);
        return taken;
    }

    /** Forgets whatever is more than {@code held} says there is. */
    public void trim(ToIntFunction<ItemStack> held) {
        for (Promise promise : List.copyOf(promises)) {
            int all = promises.stream().filter(other -> other.isFor(promise.item())).mapToInt(Promise::count).sum();
            take(promise.item(), all - held.applyAsInt(promise.item()), null);
        }
    }

    public ListTag save(HolderLookup.Provider registries) {
        ListTag saved = new ListTag();
        for (Promise promise : promises) {
            CompoundTag tag = new CompoundTag();
            tag.putString(TAG_NETWORK, promise.network());
            tag.put(TAG_ITEM, promise.item().save(registries));
            tag.putInt(TAG_COUNT, promise.count());
            saved.add(tag);
        }
        return saved;
    }

    public void load(ListTag saved, HolderLookup.Provider registries) {
        promises.clear();
        for (Tag entry : saved) {
            CompoundTag tag = (CompoundTag) entry;
            ItemStack item = ItemStack.parseOptional(registries, tag.getCompound(TAG_ITEM));
            if (!item.isEmpty()) {
                promises.add(new Promise(tag.getString(TAG_NETWORK), item, tag.getInt(TAG_COUNT)));
            }
        }
    }
}
