package dev.gkissel.forgeweave.combat;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiPredicate;

import org.jetbrains.annotations.Nullable;

import net.minecraft.core.component.DataComponentType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;

import dev.gkissel.forgeweave.item.ForgeweaveDataComponents;
import dev.gkissel.forgeweave.modifier.ModifierEntry;
import dev.gkissel.forgeweave.tool.ForgeweaveAttachments;
import dev.gkissel.forgeweave.trait.ForgeweaveTraits;
import dev.gkissel.forgeweave.trait.TraitFamilies;

/**
 * An arrow made at the Tool Station and the launcher that shot it act as one tool: every trait and
 * modifier of either one works on the hit, and one that both have works once, at the higher level. A
 * tie goes to the launcher, because what a trait saves on an arrow is gone with the arrow.
 *
 * <p>Both methods hand back a stack to resolve {@code CombatSeam}s from. The hit itself keeps the real
 * stack, so a trait that writes to its tool still writes to the one the player has.
 */
public final class Shot {

    /** {@code launcher} without what {@code arrow} has at a higher level. */
    public static ItemStack launcherSide(ItemStack launcher, ItemStack arrow) {
        return without(launcher, arrow, (mine, other) -> other > mine);
    }

    /** {@code arrow} without what {@code launcher} has at the same level or a higher one. */
    public static ItemStack arrowSide(ItemStack arrow, ItemStack launcher) {
        return without(arrow, launcher, (mine, other) -> other >= mine);
    }

    /**
     * How hard {@code projectile} was drawn, 0 to 1: the square of the draw's progress, which is what a
     * Tool Station arrow's own damage is multiplied by. 1 for anything no Forgeweave launcher shot, and
     * never quite 0, since {@link CombatSeams} divides by it.
     */
    public static float drawPower(@Nullable Entity projectile) {
        return projectile == null ? 1.0F
                : Math.max(1.0E-3F, projectile.getExistingData(ForgeweaveAttachments.DRAW_POWER.get()).orElse(1.0F));
    }

    private static ItemStack without(ItemStack stack, ItemStack other, BiPredicate<Integer, Integer> covered) {
        Map<ResourceLocation, Integer> traits = new HashMap<>();
        for (ResourceLocation id : traits(other)) {
            traits.merge(family(id), level(id), Math::max);
        }
        Map<ResourceLocation, Integer> modifiers = new HashMap<>();
        for (ModifierEntry entry : modifiers(other)) {
            modifiers.merge(entry.id(), entry.level(), Math::max);
        }
        ItemStack side = keep(stack, ForgeweaveDataComponents.TRAITS.get(), traits(stack), traits(stack).stream()
                .filter(id -> !covered.test(level(id), traits.getOrDefault(family(id), 0))).toList());
        return keep(side, ForgeweaveDataComponents.MODIFIERS.get(), modifiers(stack), modifiers(stack).stream()
                .filter(entry -> !covered.test(entry.level(), modifiers.getOrDefault(entry.id(), 0))).toList());
    }

    /** {@code stack} itself when nothing was taken out of {@code all}, otherwise a copy with {@code kept}. */
    private static <T> ItemStack keep(ItemStack stack, DataComponentType<List<T>> type, List<T> all, List<T> kept) {
        if (kept.size() == all.size()) {
            return stack;
        }
        ItemStack copy = stack.copy();
        copy.set(type, kept);
        return copy;
    }

    private static List<ResourceLocation> traits(ItemStack stack) {
        return ForgeweaveTraits.canonical(stack.getOrDefault(ForgeweaveDataComponents.TRAITS.get(), List.of()));
    }

    private static List<ModifierEntry> modifiers(ItemStack stack) {
        return stack.getOrDefault(ForgeweaveDataComponents.MODIFIERS.get(), List.of());
    }

    /** Keen Edge I and Keen Edge III are one trait at two levels. A trait with no levels is its own family. */
    private static ResourceLocation family(ResourceLocation trait) {
        TraitFamilies.Rung rung = TraitFamilies.of(trait);
        return rung == null ? trait : trait.withPath(rung.family());
    }

    private static int level(ResourceLocation trait) {
        TraitFamilies.Rung rung = TraitFamilies.of(trait);
        return rung == null ? 1 : rung.level();
    }

    private Shot() {}
}
