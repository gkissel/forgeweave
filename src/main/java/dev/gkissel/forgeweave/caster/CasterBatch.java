package dev.gkissel.forgeweave.caster;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;

/**
 * The items a Caster is melting: one kind, one target and one progress counter, however many there are.
 * Once melted the items are gone, their fluid is in the Caster's buffer and {@link #castsLeft} says how
 * many casts this batch may still pour from it.
 */
public final class CasterBatch {
    private static final String TAG_ITEM = "item";
    private static final String TAG_COUNT = "count";
    private static final String TAG_TARGET = "target";
    private static final String TAG_ORDER = "order";
    private static final String TAG_PROGRESS = "progress";
    private static final String TAG_CASTS_LEFT = "casts_left";
    private static final int NOT_MOLTEN = -1;

    private final ItemStack item;
    private final int count;
    private final CastTarget target;
    private final boolean order;
    private int progress;
    private int castsLeft = NOT_MOLTEN;

    /**
     * @param target the cast to pour into, already settled: a batch that started on the default keeps
     *               its cast when the player marks another one
     * @param order  whether the items asked for that cast themselves
     */
    public CasterBatch(ItemStack item, int count, CastTarget target, boolean order) {
        this.item = item.copyWithCount(1);
        this.count = count;
        this.target = target;
        this.order = order;
    }

    /**
     * How many items one batch takes: enough to fill {@code slots} casts together with the fluid already
     * {@code held}, never more than {@code slots} and always at least one.
     */
    public static int size(int available, int slots, int held, int perItem, int perCast) {
        long wanted = ((long) slots * perCast - held) / Math.max(1, perItem);
        return (int) Math.min(Math.min(available, slots), Math.max(1, wanted));
    }

    /** A single one of the items. */
    public ItemStack item() {
        return item;
    }

    public int count() {
        return count;
    }

    public CastTarget target() {
        return target;
    }

    public boolean isOrder() {
        return order;
    }

    public int progress() {
        return progress;
    }

    public void advance(int step) {
        progress += step;
    }

    public boolean isMolten() {
        return castsLeft != NOT_MOLTEN;
    }

    /** The items just turned into fluid, which may fill up to {@code casts} casts. */
    public void melt(int casts) {
        castsLeft = Math.max(0, casts);
    }

    public int castsLeft() {
        return Math.max(0, castsLeft);
    }

    public void poured(int casts) {
        castsLeft -= casts;
    }

    public CompoundTag save(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        // The count stays out of the stack: vanilla refuses to save more than 99 of anything.
        tag.put(TAG_ITEM, item.save(registries));
        tag.putInt(TAG_COUNT, count);
        tag.putString(TAG_TARGET, target.key());
        tag.putBoolean(TAG_ORDER, order);
        tag.putInt(TAG_PROGRESS, progress);
        tag.putInt(TAG_CASTS_LEFT, castsLeft);
        return tag;
    }

    /** {@code null} if the saved item no longer exists. */
    public static CasterBatch load(CompoundTag tag, HolderLookup.Provider registries) {
        ItemStack item = ItemStack.parseOptional(registries, tag.getCompound(TAG_ITEM));
        if (item.isEmpty() || tag.getInt(TAG_COUNT) <= 0) {
            return null;
        }
        CasterBatch batch = new CasterBatch(item, tag.getInt(TAG_COUNT),
                CastTarget.parse(tag.getString(TAG_TARGET)), tag.getBoolean(TAG_ORDER));
        batch.progress = tag.getInt(TAG_PROGRESS);
        batch.castsLeft = tag.getInt(TAG_CASTS_LEFT);
        return batch;
    }
}
