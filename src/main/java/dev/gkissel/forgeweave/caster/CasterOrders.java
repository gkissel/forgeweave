package dev.gkissel.forgeweave.caster;

import java.util.List;

import javax.annotation.Nullable;

import net.minecraft.world.item.ItemStack;

import dev.gkissel.forgeweave.block.AlloyCasterBlockEntity;
import dev.gkissel.forgeweave.block.CasterBlockEntity;

/**
 * Runs a {@link CasterStep} on a Caster. Which one behind a Hub gets it is up to
 * {@link dev.gkissel.forgeweave.block.CasterPartBlockEntity#offer}.
 */
public final class CasterOrders {

    /**
     * Whether {@code caster} can run {@code step} now, leaving out how much room it has: the right kind of
     * Caster, under the core the counts are for, with the cast on its rack and enough heat to melt every
     * input. Items never go into a cold smeltery, where they would wait for fuel that may not come, or to a
     * Caster that a redstone signal stops.
     */
    public static boolean canRun(CasterBlockEntity caster, CasterStep step) {
        return target(caster, step) != null && caster.takesOrders()
                && (step.core() == null || step.core().yieldMultiplier() == caster.oreYield())
                && caster.isReadyFor(step.inputs().stream().map(input -> input.items().getFirst()).toList());
    }

    /**
     * Takes {@code items} for {@code step}, all of them or none.
     *
     * @param simulate answers without taking anything
     */
    public static boolean accept(CasterBlockEntity caster, CasterStep step, List<ItemStack> items, boolean simulate) {
        CastTarget target = target(caster, step);
        return target != null && canRun(caster, step) && caster.accept(items, target, target.alloy(), simulate);
    }

    /** What {@code step} asks for that {@code caster} has, or {@code null} without the cast. */
    @Nullable
    private static CastTarget target(CasterBlockEntity caster, CasterStep step) {
        return step.isAlloy() != caster instanceof AlloyCasterBlockEntity ? null
                : step.targets().stream().filter(target -> caster.rack().find(target) != null).findFirst().orElse(null);
    }

    private CasterOrders() {}
}
