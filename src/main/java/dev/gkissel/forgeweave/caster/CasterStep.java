package dev.gkissel.forgeweave.caster;

import java.util.List;

import javax.annotation.Nullable;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import dev.gkissel.forgeweave.block.SmelteryCore;

/**
 * One thing a Caster can be told to make: these items in, that result out. It is what a recipe page shows,
 * in whole numbers without a drop left over, so automation can plan with it and order any multiple as a
 * {@link PatternOrder}. The cast and the alloy are the Caster's to find, as they are for any such order.
 *
 * @param id      the same on the client and the server, and from one start to the next
 * @param isAlloy whether this is the Alloy Caster's work rather than the seared Caster's
 * @param core    the core these counts are for, or {@code null} when they are the same under every core
 * @param inputs  one for a seared Caster, one per metal of the alloy for an Alloy Caster
 * @param outputs the casts, and those of a byproduct after them
 */
public record CasterStep(ResourceLocation id, boolean isAlloy, @Nullable SmelteryCore core, List<Input> inputs, List<ItemStack> outputs) {

    /** {@code count} of any one of {@code items}. */
    public record Input(List<ItemStack> items, int count) {
        public boolean takes(ItemStack stack) {
            return items.stream().anyMatch(item -> ItemStack.isSameItemSameComponents(item, stack));
        }
    }

    /** This step once, with the first item for each input that takes several. */
    public PatternOrder once() {
        return new PatternOrder(inputs.stream().map(input -> input.items().getFirst().copyWithCount(input.count())).toList(), outputs);
    }

    /**
     * This step as often as {@code stack} pays for, or {@code null} if that is no whole number of times or
     * {@code stack} is no part of it. Other metals are given as the first item that melts into them.
     */
    @Nullable
    public PatternOrder orderFor(ItemStack stack) {
        for (Input paid : inputs) {
            if (paid.takes(stack)) {
                int times = stack.getCount() / paid.count();
                return times * paid.count() != stack.getCount() ? null : new PatternOrder(inputs.stream()
                        .map(input -> input == paid ? stack.copy() : input.items().getFirst().copyWithCount(input.count() * times))
                        .toList(), outputs(times));
            }
        }
        return null;
    }

    /** This step for exactly {@code items}. A Caster refuses the order if they don't come to that. */
    public PatternOrder orderOf(List<ItemStack> items) {
        Input first = inputs.getFirst();
        return new PatternOrder(items, outputs(Math.ceilDiv(items.stream().filter(first::takes).mapToInt(ItemStack::getCount).sum(), first.count())));
    }

    private List<ItemStack> outputs(int times) {
        return outputs.stream().map(output -> output.copyWithCount(output.getCount() * times)).toList();
    }
}
