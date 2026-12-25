package dev.gkissel.forgeweave.caster;

import java.util.List;

import javax.annotation.Nullable;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import dev.gkissel.forgeweave.block.SmelteryCore;

/**
 * One thing a Caster can be told to make: these items, this cast, that result. It is what a recipe page
 * shows, in whole numbers without a drop left over, so automation can plan with it and order any multiple.
 *
 * @param id      the same on the client and the server, and from one start to the next
 * @param targets what it is cast in, with the alloy an Alloy Caster is to make. More than one only where a
 *                recipe takes any of several casts, and then the first on the rack is used
 * @param casts   the cast items behind {@code targets}, in the same order. Empty for the basin
 * @param core    the core these counts are for, or {@code null} when they are the same under every core
 * @param inputs  one for a seared Caster, one per metal of the alloy for an Alloy Caster
 * @param outputs the casts, and those of a byproduct after them
 */
public record CasterStep(ResourceLocation id, List<CastTarget> targets, List<ItemStack> casts, @Nullable SmelteryCore core,
        List<Input> inputs, List<ItemStack> outputs) {

    /** {@code count} of any one of {@code items}. */
    public record Input(List<ItemStack> items, int count) {
        public boolean takes(ItemStack stack) {
            return items.stream().anyMatch(item -> ItemStack.isSameItemSameComponents(item, stack));
        }
    }

    /** Whether this is the Alloy Caster's work rather than the seared Caster's. */
    public boolean isAlloy() {
        return targets.getFirst().alloy() != null;
    }

    public boolean usesBasin() {
        return targets.getFirst().isBasin();
    }

    /**
     * Everything it takes to run this as often as {@code stack} pays for, or an empty list if that is no
     * whole number of times or {@code stack} is no part of it. Other metals are given as the first item
     * that melts into them.
     */
    public List<ItemStack> orderFor(ItemStack stack) {
        for (Input paid : inputs) {
            if (paid.takes(stack)) {
                int times = stack.getCount() / paid.count();
                return times * paid.count() != stack.getCount() ? List.of() : inputs.stream()
                        .map(input -> input == paid ? stack.copy() : input.items().getFirst().copyWithCount(input.count() * times))
                        .toList();
            }
        }
        return List.of();
    }
}
