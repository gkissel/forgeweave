package dev.gkissel.forgeweave.caster;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/**
 * The items a Caster is melting: one target and one progress counter, however many there are. A seared Caster
 * melts one kind at a time, an Alloy Caster one or more for each metal of the alloy.
 * Once melted the items are gone, their fluid is in the Caster's buffer and {@link #castsLeft} says how
 * many casts this batch may still pour from it.
 */
public final class CasterBatch {
    private static final String TAG_ITEM = "item";
    private static final String TAG_COUNT = "count";
    private static final String TAG_MORE = "more";
    private static final String TAG_TARGET = "target";
    private static final String TAG_ORDER = "order";
    private static final String TAG_PROGRESS = "progress";
    private static final String TAG_CASTS_LEFT = "casts_left";
    private static final int NOT_MOLTEN = -1;

    /** {@code count} of {@code item}, which is a single one. */
    public record Part(ItemStack item, int count) {
        public Part {
            item = item.copyWithCount(1);
        }

        private void save(ValueOutput output) {
            // The count stays out of the stack: vanilla refuses to save more than 99 of anything.
            output.store(TAG_ITEM, ItemStack.CODEC, item);
            output.putInt(TAG_COUNT, count);
        }

        private static void load(ValueInput input, List<Part> into) {
            ItemStack item = input.read(TAG_ITEM, ItemStack.CODEC).orElse(ItemStack.EMPTY);
            int count = input.getIntOr(TAG_COUNT, 0);
            if (!item.isEmpty() && count > 0) {
                into.add(new Part(item, count));
            }
        }
    }

    private final List<Part> parts;
    private final CastTarget target;
    private final boolean order;
    private int progress;
    private int castsLeft = NOT_MOLTEN;

    /**
     * @param target the cast to pour into, already settled: a batch that started on the default keeps
     *               its cast when the player marks another one
     * @param order  whether the items asked for that cast themselves
     */
    public CasterBatch(List<Part> parts, CastTarget target, boolean order) {
        this.parts = List.copyOf(parts);
        this.target = target;
        this.order = order;
    }

    public CasterBatch(ItemStack item, int count, CastTarget target, boolean order) {
        this(List.of(new Part(item, count)), target, order);
    }

    /**
     * How many items one batch takes: enough to fill {@code slots} casts together with the fluid already
     * {@code held}, never more than {@code slots} and always at least one.
     */
    public static int size(int available, int slots, int held, int perItem, int perCast) {
        long wanted = ((long) slots * perCast - held) / Math.max(1, perItem);
        return (int) Math.min(Math.min(available, slots), Math.max(1, wanted));
    }

    /** Everything in it, at least one kind. */
    public List<Part> parts() {
        return parts;
    }

    /** A single one of the first kind. */
    public ItemStack item() {
        return parts.getFirst().item();
    }

    /** How many of the first kind. */
    public int count() {
        return parts.getFirst().count();
    }

    public CastTarget target() {
        return target;
    }

    public boolean isOrder() {
        return order;
    }

    /** What its items were put in for: their own cast, or the default even when that is the same one. */
    public CastTarget askedFor() {
        return order ? target : CastTarget.DEFAULT;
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
        parts.getFirst().save(output);
        if (parts.size() > 1) {
            ValueOutput.ValueOutputList more = output.childrenList(TAG_MORE);
            parts.stream().skip(1).forEach(part -> part.save(more.addChild()));
        }
        output.putString(TAG_TARGET, target.key());
        output.putBoolean(TAG_ORDER, order);
        output.putInt(TAG_PROGRESS, progress);
        output.putInt(TAG_CASTS_LEFT, castsLeft);
    }

    /** {@code null} if none of the saved items exists any more. */
    public static CasterBatch load(ValueInput input) {
        List<Part> parts = new ArrayList<>();
        Part.load(input, parts);
        for (ValueInput more : input.childrenListOrEmpty(TAG_MORE)) {
            Part.load(more, parts);
        }
        if (parts.isEmpty()) {
            return null;
        }
        CasterBatch batch = new CasterBatch(parts, CastTarget.parse(input.getStringOr(TAG_TARGET, "")), input.getBooleanOr(TAG_ORDER, false));
        batch.progress = input.getIntOr(TAG_PROGRESS, 0);
        batch.castsLeft = input.getIntOr(TAG_CASTS_LEFT, 0);
        return batch;
    }
}
