package dev.gkissel.forgeweave.caster;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/**
 * What waits to be melted. Every stack remembers its {@link CastTarget} and when it arrived, and the
 * Caster works through them in that order. Stacks with different targets never merge.
 *
 * <p>A hopper that keeps topping up the first stack must not hold back an order behind it, so a stack
 * only keeps its place in the queue for the items it had when the next stack arrived ({@link #due}).
 * Once those are gone, whatever is left goes to the back.
 */
public final class CasterInput extends SimpleContainer {
    public static final int SLOTS = 9;

    private static final String TAG_ITEMS = "items";
    private static final String TAG_SLOT = "slot";
    private static final String TAG_STACK = "stack";
    private static final String TAG_TARGET = "target";
    private static final String TAG_ARRIVAL = "arrival";
    private static final String TAG_DUE = "due";

    private final Runnable onChanged;
    private final CastTarget[] targets = new CastTarget[SLOTS];
    private final long[] arrivals = new long[SLOTS];
    private final int[] due = new int[SLOTS];
    /** What each slot held after the last change. Vanilla slots grow a stack in place and only report it afterwards. */
    private final ItemStack[] known = new ItemStack[SLOTS];
    private long nextArrival = 1;

    public CasterInput(Runnable onChanged) {
        super(SLOTS);
        this.onChanged = onChanged;
        Arrays.fill(targets, CastTarget.DEFAULT);
        Arrays.fill(known, ItemStack.EMPTY);
    }

    public CastTarget target(int slot) {
        return targets[slot];
    }

    /** The occupied slots, first come first. */
    public List<Integer> queue() {
        List<Integer> queue = new ArrayList<>(SLOTS);
        for (int slot = 0; slot < SLOTS; slot++) {
            if (!getItem(slot).isEmpty()) {
                queue.add(slot);
            }
        }
        queue.sort(Comparator.comparingLong(slot -> arrivals[slot]));
        return queue;
    }

    /** Whether {@code stack} could join {@code slot}, leaving out how much room there is. */
    public boolean accepts(int slot, ItemStack stack, CastTarget target) {
        ItemStack held = getItem(slot);
        return held.isEmpty() || targets[slot].equals(target) && ItemStack.isSameItemSameComponents(held, stack);
    }

    /** Adds what fits of {@code stack} to one slot and returns how much that was. */
    public int insert(int slot, ItemStack stack, CastTarget target, boolean simulate) {
        if (stack.isEmpty() || !accepts(slot, stack, target)) {
            return 0;
        }
        int fits = Math.min(stack.getCount(), getMaxStackSize(stack) - getItem(slot).getCount());
        if (fits > 0 && !simulate) {
            add(slot, stack, fits, target);
            setChanged();
        }
        return Math.max(0, fits);
    }

    /** Adds every stack, or changes nothing and returns {@code false}. */
    public boolean insertAll(List<ItemStack> stacks, CastTarget target, boolean simulate) {
        int[] room = new int[SLOTS];
        List<Runnable> moves = new ArrayList<>();
        ItemStack[] claimed = new ItemStack[SLOTS];
        for (ItemStack stack : stacks) {
            int left = stack.getCount();
            for (boolean empty : new boolean[] {false, true}) {
                for (int slot = 0; slot < SLOTS && left > 0; slot++) {
                    ItemStack held = claimed[slot] == null ? getItem(slot) : claimed[slot];
                    boolean mine = claimed[slot] != null ? ItemStack.isSameItemSameComponents(held, stack)
                            : accepts(slot, stack, target);
                    if (!mine || held.isEmpty() != empty) {
                        continue;
                    }
                    int fits = Math.min(left, getMaxStackSize(stack) - getItem(slot).getCount() - room[slot]);
                    if (fits <= 0) {
                        continue;
                    }
                    room[slot] += fits;
                    claimed[slot] = stack;
                    left -= fits;
                    int into = slot;
                    moves.add(() -> add(into, stack, fits, target));
                }
            }
            if (left > 0) {
                return false;
            }
        }
        if (!simulate && !moves.isEmpty()) {
            moves.forEach(Runnable::run);
            setChanged();
        }
        return true;
    }

    private void add(int slot, ItemStack stack, int count, CastTarget target) {
        ItemStack held = getItem(slot);
        if (held.isEmpty()) {
            getItems().set(slot, stack.copyWithCount(count));
            arrive(slot, target);
        } else {
            boolean last = isLast(slot);
            held.grow(count);
            due[slot] += last ? count : 0;
        }
        known[slot] = getItem(slot).copy();
    }

    /** How many items share the item and target of the one in {@code slot}. */
    public int available(int slot) {
        int total = 0;
        for (int other = 0; other < SLOTS; other++) {
            total += matches(slot, other) ? getItem(other).getCount() : 0;
        }
        return total;
    }

    /**
     * Takes {@code count} items like the one in {@code slot}, that slot first and then the others in
     * order of arrival. One melt takes as long for ninety items as for one, so filling a batch from
     * further down the queue delays nobody.
     */
    public void take(int slot, int count) {
        ItemStack wanted = getItem(slot).copy();
        CastTarget target = targets[slot];
        List<Integer> queue = queue();
        queue.remove((Integer) slot);
        queue.addFirst(slot);
        for (int from : queue) {
            if (count <= 0) {
                break;
            }
            ItemStack held = getItem(from);
            if (!targets[from].equals(target) || !ItemStack.isSameItemSameComponents(held, wanted)) {
                continue;
            }
            int taken = Math.min(count, held.getCount());
            count -= taken;
            held.shrink(taken);
            due[from] -= taken;
            if (held.isEmpty()) {
                getItems().set(from, ItemStack.EMPTY);
                targets[from] = CastTarget.DEFAULT;
            } else if (due[from] <= 0) {
                arrive(from, target);
            }
            known[from] = getItem(from).copy();
        }
        setChanged();
    }

    private boolean matches(int slot, int other) {
        return !getItem(other).isEmpty() && targets[slot].equals(targets[other])
                && ItemStack.isSameItemSameComponents(getItem(slot), getItem(other));
    }

    private void arrive(int slot, CastTarget target) {
        targets[slot] = target;
        arrivals[slot] = nextArrival++;
        due[slot] = getItem(slot).getCount();
    }

    private boolean isLast(int slot) {
        for (int other = 0; other < SLOTS; other++) {
            if (!getItem(other).isEmpty() && arrivals[other] > arrivals[slot]) {
                return false;
            }
        }
        return true;
    }

    @Override
    public void setChanged() {
        for (int slot = 0; slot < SLOTS; slot++) {
            ItemStack now = getItem(slot);
            ItemStack before = known[slot];
            if (now.isEmpty()) {
                targets[slot] = CastTarget.DEFAULT;
            } else if (!ItemStack.isSameItemSameComponents(now, before)) {
                arrive(slot, CastTarget.DEFAULT); // a player put a new stack here
            } else if (now.getCount() > before.getCount()) {
                due[slot] += isLast(slot) ? now.getCount() - before.getCount() : 0;
            } else {
                due[slot] = Math.min(due[slot], now.getCount());
            }
            if (!ItemStack.matches(now, before)) {
                known[slot] = now.copy();
            }
        }
        super.setChanged();
        onChanged.run();
    }

    /** Everything a transaction may change here. */
    public record Snapshot(List<ItemStack> items, CastTarget[] targets, long[] arrivals, int[] due, long nextArrival) {}

    public Snapshot snapshot() {
        return new Snapshot(getItems().stream().map(ItemStack::copy).toList(), targets.clone(), arrivals.clone(),
                due.clone(), nextArrival);
    }

    public void restore(Snapshot snapshot) {
        for (int slot = 0; slot < SLOTS; slot++) {
            getItems().set(slot, snapshot.items().get(slot).copy());
            known[slot] = snapshot.items().get(slot).copy();
            targets[slot] = snapshot.targets()[slot];
            arrivals[slot] = snapshot.arrivals()[slot];
            due[slot] = snapshot.due()[slot];
        }
        nextArrival = snapshot.nextArrival();
    }

    public void save(ValueOutput output) {
        ValueOutput.ValueOutputList items = output.childrenList(TAG_ITEMS);
        for (int slot = 0; slot < SLOTS; slot++) {
            if (getItem(slot).isEmpty()) {
                continue;
            }
            ValueOutput entry = items.addChild();
            entry.putInt(TAG_SLOT, slot);
            entry.store(TAG_STACK, ItemStack.CODEC, getItem(slot));
            entry.putString(TAG_TARGET, targets[slot].key());
            entry.putLong(TAG_ARRIVAL, arrivals[slot]);
            entry.putInt(TAG_DUE, due[slot]);
        }
    }

    public void load(ValueInput input) {
        getItems().clear();
        Arrays.fill(targets, CastTarget.DEFAULT);
        nextArrival = 1;
        for (ValueInput entry : input.childrenListOrEmpty(TAG_ITEMS)) {
            int slot = entry.getIntOr(TAG_SLOT, 0);
            ItemStack stack = entry.read(TAG_STACK, ItemStack.CODEC).orElse(ItemStack.EMPTY);
            if (slot < 0 || slot >= SLOTS || stack.isEmpty()) {
                continue;
            }
            getItems().set(slot, stack);
            targets[slot] = CastTarget.parse(entry.getStringOr(TAG_TARGET, ""));
            arrivals[slot] = entry.getLongOr(TAG_ARRIVAL, 0);
            due[slot] = entry.getIntOr(TAG_DUE, 0);
            nextArrival = Math.max(nextArrival, arrivals[slot] + 1);
        }
        for (int slot = 0; slot < SLOTS; slot++) {
            known[slot] = getItem(slot).copy();
        }
    }
}
