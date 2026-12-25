package dev.gkissel.forgeweave.compat.rs2;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import net.minecraft.world.item.ItemStack;

import net.neoforged.neoforge.transfer.item.ItemResource;

/**
 * A Refined Storage pattern that an Autocrafter hands over the items of. By these {@link AutocrafterItems}
 * tells whether more is to come and what the items are for.
 *
 * @param items     what each of its slots takes
 * @param itemsOnly whether that is all, or it takes a fluid or the like as well, which no Caster does
 * @param outputs   what it wants for them, and empty if some of that isn't an item
 */
public record SentPattern(List<Slot> items, boolean itemsOnly, Map<ItemResource, Long> outputs) {

    /** {@code amount} of any mix of {@code choices}. */
    public record Slot(long amount, Set<ItemResource> choices) {}

    /**
     * What {@code patterns} want for {@code handedOver}, or nothing if none of them takes just that or if two
     * that do want different things. If they only differ in how many, the lowest number counts. The list is
     * empty if they want something that isn't an item.
     */
    static Optional<List<ItemStack>> resultOf(List<SentPattern> patterns, List<ItemStack> handedOver) {
        Map<ItemResource, Long> wanted = null;
        for (SentPattern pattern : patterns) {
            if (!pattern.isAll(handedOver)) {
                continue;
            }
            if (wanted == null) {
                wanted = new LinkedHashMap<>(pattern.outputs);
            } else if (wanted.keySet().equals(pattern.outputs.keySet())) {
                wanted.replaceAll((item, count) -> Math.min(count, pattern.outputs.get(item)));
            } else {
                return Optional.empty();
            }
        }
        return Optional.ofNullable(wanted).map(results ->
                results.entrySet().stream().map(result ->
                        result.getKey().toStack((int) Math.min(result.getValue(), Integer.MAX_VALUE))).toList());
    }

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
