package dev.gkissel.forgeweave.caster;

import java.util.List;

import net.minecraft.world.item.ItemStack;

import dev.gkissel.forgeweave.block.CasterBlockEntity;
import dev.gkissel.forgeweave.block.CasterPartBlockEntity;

/**
 * A crafting pattern of a storage mod turned into an order for a Caster: so many items in, so many out. It
 * names no type of such a mod, so AE2 and Refined Storage 2 share it, and a {@link CasterStep} that Super
 * Cool Calculator runs becomes one too.
 *
 * <p>The network waits for exactly what the pattern promises. So the cast and the alloy are the ones that
 * really give that on the core at hand, and a pattern that promises more than comes out is refused while
 * its items are still in the network. More than promised is fine: the network stores what it gets.
 *
 * @param inputs  what the network hands over, one stack for each kind however many there are of it
 * @param outputs what the pattern promises, one stack for each kind
 */
public record PatternOrder(List<ItemStack> inputs, List<ItemStack> outputs) {

    /**
     * Gives the whole order to one Caster that can make it, {@code block} itself or one behind a Hub. Returns
     * whether one took it.
     *
     * @param network  who the results are for, see {@link OrderNetworks}
     * @param simulate answers without giving anything. The real thing then goes through in the same tick
     */
    public boolean placeIn(CasterPartBlockEntity block, String network, boolean simulate) {
        return !inputs.isEmpty() && !outputs.isEmpty() && block.offer(caster -> giveTo(caster, network, simulate), simulate);
    }

    /** {@link #placeIn} for {@code caster} and no other. */
    public boolean giveTo(CasterBlockEntity caster, String network, boolean simulate) {
        return caster.ordersMaking(outputs.getFirst(), inputs).stream().anyMatch(order ->
                isCoveredBy(caster.resultOf(inputs, order)) && caster.accept(inputs, order, network, simulate));
    }

    /**
     * Whether {@code caster} would begin on this if it had nothing else to do. Leaves out how much room it
     * has, and is cheap enough to ask every tick.
     */
    public boolean isWorkFor(CasterBlockEntity caster) {
        return caster.isReadyFor(inputs) && caster.ordersMaking(outputs.getFirst(), inputs).stream()
                .anyMatch(order -> isCoveredBy(caster.yieldOf(inputs, order)));
    }

    private boolean isCoveredBy(List<ItemStack> results) {
        return outputs.stream().allMatch(wanted -> results.stream()
                .filter(result -> ItemStack.isSameItemSameComponents(result, wanted))
                .mapToInt(ItemStack::getCount).sum() >= wanted.getCount());
    }
}
