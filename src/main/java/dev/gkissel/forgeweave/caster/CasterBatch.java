package dev.gkissel.forgeweave.caster;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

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

    public void save(ValueOutput output) {
        // The count stays out of the stack: vanilla refuses to save more than 99 of anything.
        output.store(TAG_ITEM, ItemStack.CODEC, item);
        output.putInt(TAG_COUNT, count);
        output.putString(TAG_TARGET, target.key());
        output.putBoolean(TAG_ORDER, order);
        output.putInt(TAG_PROGRESS, progress);
        output.putInt(TAG_CASTS_LEFT, castsLeft);
    }

    /** {@code null} if the saved item no longer exists. */
    public static CasterBatch load(ValueInput input) {
        ItemStack item = input.read(TAG_ITEM, ItemStack.CODEC).orElse(ItemStack.EMPTY);
        if (item.isEmpty() || input.getIntOr(TAG_COUNT, 0) <= 0) {
            return null;
        }
        CasterBatch batch = new CasterBatch(item, input.getIntOr(TAG_COUNT, 0),
                CastTarget.parse(input.getStringOr(TAG_TARGET, "")), input.getBooleanOr(TAG_ORDER, false));
        batch.progress = input.getIntOr(TAG_PROGRESS, 0);
        batch.castsLeft = input.getIntOr(TAG_CASTS_LEFT, 0);
        return batch;
    }
}
