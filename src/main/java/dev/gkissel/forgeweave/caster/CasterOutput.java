package dev.gkissel.forgeweave.caster;

import java.util.List;
import java.util.function.Supplier;

import javax.annotation.Nullable;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;

import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;

/**
 * Finished casts waiting to be taken out or pushed on. Some may belong to a network that ordered them. The
 * other networks neither see nor get those, and everyone else does: a player, a chest, a pipe.
 */
public final class CasterOutput extends SimpleContainer {
    public static final int SLOTS = 9;

    private static final String TAG_KEPT = "kept";

    private final Runnable onChanged;
    private final Promises kept = new Promises();

    public CasterOutput(Runnable onChanged) {
        super(SLOTS);
        this.onChanged = onChanged;
    }

    @Override
    public void setChanged() {
        super.setChanged();
        if (!kept.isEmpty()) { // a player took some
            kept.trim(this::held);
        }
        onChanged.run();
    }

    private int held(ItemStack item) {
        return getItems().stream().filter(held -> ItemStack.isSameItemSameComponents(held, item)).mapToInt(ItemStack::getCount).sum();
    }

    /** What {@code network} finds in {@code slot}, or whoever is no network with {@code null}. */
    public ItemStack visible(int slot, @Nullable String network) {
        ItemStack held = getItem(slot);
        if (network == null || held.isEmpty() || kept.isEmpty()) {
            return held;
        }
        int others = kept.toOthers(network, held);
        for (int last = SLOTS - 1; last > slot && others > 0; last--) { // theirs fill the last slots first
            others -= ItemStack.isSameItemSameComponents(getItem(last), held) ? getItem(last).getCount() : 0;
        }
        return others <= 0 ? held : held.copyWithCount(Math.max(0, held.getCount() - others));
    }

    /** Asks who takes from here only if that makes a difference. */
    @Nullable
    public String networkOf(Supplier<String> network) {
        return kept.isEmpty() ? null : network.get();
    }

    /** Takes up to {@code amount} of what is {@link #visible}. */
    public ItemStack take(int slot, int amount, @Nullable String network, boolean simulate) {
        ItemStack visible = visible(slot, network);
        int count = Math.min(amount, visible.getCount());
        if (count <= 0 || simulate) {
            return visible.copyWithCount(Math.max(0, count));
        }
        if (network != null) {
            kept.take(visible, count, network);
        }
        return removeItem(slot, count);
    }

    /** How many more times {@code result} fits. */
    public int room(ItemStack result) {
        if (result.isEmpty()) {
            return 0;
        }
        int free = 0;
        for (ItemStack held : getItems()) {
            if (held.isEmpty()) {
                free += getMaxStackSize(result);
            } else if (ItemStack.isSameItemSameComponents(held, result)) {
                free += Math.max(0, getMaxStackSize(result) - held.getCount());
            }
        }
        return free / result.getCount();
    }

    /** Adds {@code result} {@code times} over, for whoever {@code promised} says. Ask {@link #room} first. */
    public void add(ItemStack result, int times, List<Promises.Promise> promised) {
        promised.forEach(promise -> kept.add(promise.network(), promise.item(), promise.count()));
        add(result, times);
    }

    /** Adds {@code result} {@code times} over. Ask {@link #room} first. */
    public void add(ItemStack result, int times) {
        int left = result.getCount() * times;
        for (boolean empty : new boolean[] {false, true}) {
            for (int slot = 0; slot < SLOTS && left > 0; slot++) {
                ItemStack held = getItem(slot);
                if (held.isEmpty() != empty || !empty && !ItemStack.isSameItemSameComponents(held, result)) {
                    continue;
                }
                int fits = Math.min(left, getMaxStackSize(result) - held.getCount());
                if (fits > 0) {
                    getItems().set(slot, result.copyWithCount(held.getCount() + fits));
                    left -= fits;
                }
            }
        }
        setChanged();
    }

    /** Moves what fits into {@code destination}, out of what is for {@code network}, see {@link #visible}. */
    public void pushInto(IItemHandler destination, @Nullable String network) {
        for (int slot = 0; slot < SLOTS; slot++) {
            ItemStack offered = visible(slot, network);
            if (!offered.isEmpty()) {
                int moved = offered.getCount() - ItemHandlerHelper.insertItemStacked(destination, offered.copy(), false).getCount();
                take(slot, moved, network, false);
            }
        }
    }

    public CompoundTag save(HolderLookup.Provider registries) {
        CompoundTag tag = ContainerHelper.saveAllItems(new CompoundTag(), getItems(), true, registries);
        if (!kept.isEmpty()) {
            tag.put(TAG_KEPT, kept.save(registries));
        }
        return tag;
    }

    public void load(CompoundTag tag, HolderLookup.Provider registries) {
        getItems().clear();
        ContainerHelper.loadAllItems(tag, getItems(), registries);
        kept.load(tag.getList(TAG_KEPT, Tag.TAG_COMPOUND), registries);
    }
}
