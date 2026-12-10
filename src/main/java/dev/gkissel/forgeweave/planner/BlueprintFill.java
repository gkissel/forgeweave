package dev.gkissel.forgeweave.planner;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

import net.minecraft.world.item.ItemStack;

/**
 * Which inventory stack goes into which station slot for a one-click assembly (issue #1240), worked
 * out before anything moves. Pure, so a unit test can drive it with plain stacks: the menu
 * ({@code ToolStationMenu#fillFromBlueprint}) runs the plan on the server, and the screen runs the
 * same plan on its client mirror to mark the parts that are still missing.
 *
 * @param moves one per station slot that needs a part from the inventory
 * @param clear station slots holding something the plan does not want there
 * @param missing station slots no inventory stack can fill; when non-empty nothing may move
 */
public record BlueprintFill(List<Move> moves, List<Integer> clear, List<Integer> missing) {

    /** Take one item from inventory slot {@code from} into station slot {@code to}. */
    public record Move(int from, int to) {}

    public boolean complete() {
        return missing.isEmpty();
    }

    /**
     * @param wanted one test per station slot, in the tool's part order
     * @param station what those station slots hold now
     * @param inventory the player's inventory, by slot index
     */
    public static BlueprintFill plan(List<Predicate<ItemStack>> wanted, List<ItemStack> station,
            List<ItemStack> inventory) {
        List<Move> moves = new ArrayList<>();
        List<Integer> clear = new ArrayList<>();
        List<Integer> missing = new ArrayList<>();
        // How many items each inventory slot has already promised, so a stack of four knife blades
        // fills all four of a shuriken's slots.
        int[] taken = new int[inventory.size()];
        for (int to = 0; to < wanted.size(); to++) {
            Predicate<ItemStack> test = wanted.get(to);
            ItemStack current = to < station.size() ? station.get(to) : ItemStack.EMPTY;
            if (!current.isEmpty() && test.test(current)) {
                continue;
            }
            int from = find(test, inventory, taken);
            if (from < 0) {
                missing.add(to);
                continue;
            }
            taken[from]++;
            moves.add(new Move(from, to));
            if (!current.isEmpty()) {
                clear.add(to);
            }
        }
        return new BlueprintFill(List.copyOf(moves), List.copyOf(clear), List.copyOf(missing));
    }

    private static int find(Predicate<ItemStack> test, List<ItemStack> inventory, int[] taken) {
        for (int i = 0; i < inventory.size(); i++) {
            ItemStack stack = inventory.get(i);
            if (stack.getCount() > taken[i] && test.test(stack)) {
                return i;
            }
        }
        return -1;
    }
}
