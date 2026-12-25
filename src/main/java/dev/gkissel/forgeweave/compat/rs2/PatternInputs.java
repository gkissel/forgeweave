package dev.gkissel.forgeweave.compat.rs2;

import java.util.List;
import java.util.Set;

import net.minecraft.world.item.ItemStack;

import net.neoforged.neoforge.transfer.item.ItemResource;

/**
 * What a Refined Storage pattern asks for, by which {@link AutocrafterItems} tells whether more is to come.
 *
 * @param items     what each of its slots takes
 * @param itemsOnly whether that is all, or it wants a fluid or the like as well, which no Caster takes
 */
public record PatternInputs(List<Slot> items, boolean itemsOnly) {

    /** {@code amount} of any mix of {@code choices}. */
    public record Slot(long amount, Set<ItemResource> choices) {}

    /** Whether {@code handedOver} is all of its items. */
    boolean isAll(List<ItemStack> handedOver) {
        return fits(handedOver) && count(handedOver) == total();
    }

    /** Whether {@code handedOver} can be some of its items, with the rest to come. */
    boolean isPart(List<ItemStack> handedOver) {
        return fits(handedOver) && count(handedOver) < total();
    }

    private boolean fits(List<ItemStack> handedOver) {
        return handedOver.stream().allMatch(stack -> stack.getCount() <= items.stream()
                .filter(slot -> slot.choices().contains(ItemResource.of(stack))).mapToLong(Slot::amount).sum());
    }

    private long total() {
        return items.stream().mapToLong(Slot::amount).sum();
    }

    private static long count(List<ItemStack> stacks) {
        return stacks.stream().mapToLong(ItemStack::getCount).sum();
    }
}
