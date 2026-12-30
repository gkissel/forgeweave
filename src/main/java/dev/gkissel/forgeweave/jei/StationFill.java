package dev.gkissel.forgeweave.jei;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.stream.IntStream;

import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import dev.gkissel.forgeweave.menu.ToolStationMenu;

/**
 * What a recipe viewer's fill button needs to know before it clears the Tool Station's slots and loads
 * them again. JEI and EMI both drop what does not fit back into the inventory on the ground, without a word.
 */
public final class StationFill {
    private StationFill() {}

    /**
     * Whether the player's inventory takes back what is loaded in {@code cleared}, once {@code wanted} is
     * taken out of the two. The viewers do not say which they take from first, so both ways have to fit.
     */
    public static boolean hasRoom(ToolStationMenu menu, Collection<Slot> cleared, List<ItemStack> wanted) {
        List<ItemStack> inventory = menu.slots.subList(ToolStationMenu.CONTAINER_SLOTS, menu.slots.size()).stream()
                .map(Slot::getItem).toList();
        return hasRoom(inventory, cleared.stream().map(Slot::getItem).toList(), wanted);
    }

    static boolean hasRoom(List<ItemStack> inventory, List<ItemStack> loaded, List<ItemStack> wanted) {
        return fitsBack(inventory, loaded, wanted, true) && fitsBack(inventory, loaded, wanted, false);
    }

    private static boolean fitsBack(List<ItemStack> inventory, List<ItemStack> loaded, List<ItemStack> wanted,
            boolean loadedFirst) {
        List<ItemStack> kept = copies(inventory);
        List<ItemStack> rest = copies(loaded);
        for (ItemStack stack : wanted) {
            int left = take(loadedFirst ? rest : kept, stack, stack.getCount());
            take(loadedFirst ? kept : rest, stack, left);
        }
        return rest.stream().allMatch(stack -> putBack(kept, stack));
    }

    /** Takes {@code count} of {@code wanted}'s item out of {@code stacks} and says how many were not there. */
    private static int take(List<ItemStack> stacks, ItemStack wanted, int count) {
        for (ItemStack stack : stacks) {
            if (count > 0 && ItemStack.isSameItemSameComponents(stack, wanted)) {
                int taken = Math.min(count, stack.getCount());
                stack.shrink(taken);
                count -= taken;
            }
        }
        return count;
    }

    private static boolean putBack(List<ItemStack> inventory, ItemStack stack) {
        int left = stack.getCount();
        for (ItemStack held : inventory) {
            if (left > 0 && !held.isEmpty() && ItemStack.isSameItemSameComponents(held, stack)) {
                int moved = Math.min(left, held.getMaxStackSize() - held.getCount());
                held.grow(moved);
                left -= moved;
            }
        }
        for (int i = 0; i < inventory.size() && left > 0; i++) {
            if (inventory.get(i).isEmpty()) {
                inventory.set(i, stack.copyWithCount(left));
                left = 0;
            }
        }
        return left == 0;
    }

    private static List<ItemStack> copies(List<ItemStack> stacks) {
        List<ItemStack> copies = new ArrayList<>();
        stacks.forEach(stack -> copies.add(stack.copy()));
        return copies;
    }

    /**
     * How many more times {@code inputs} may go into {@code slots}, by position, before one of them is over a
     * stack. EMI adds to what is loaded already, and only counts it when the slots hold this recipe and
     * nothing else, so this counts the same way.
     */
    public static int roomForMore(List<ItemStack> inputs, List<ItemStack> slots) {
        int most = inputs.stream().filter(input -> !input.isEmpty())
                .mapToInt(input -> input.getMaxStackSize() / input.getCount()).min().orElse(0);
        int loaded = IntStream.range(0, inputs.size()).map(i -> {
            ItemStack input = inputs.get(i);
            ItemStack held = slots.get(i);
            if (input.isEmpty()) {
                return held.isEmpty() ? Integer.MAX_VALUE : 0;
            }
            return ItemStack.isSameItemSameComponents(input, held) ? held.getCount() / input.getCount() : 0;
        }).min().orElse(0);
        return Math.max(0, most - loaded);
    }
}
