package dev.gkissel.forgeweave.jei;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;

import dev.gkissel.forgeweave.block.SmelteryCore;
import dev.gkissel.forgeweave.caster.CasterRecipes;
import dev.gkissel.forgeweave.casting.CastingRecipe;
import dev.gkissel.forgeweave.recipe.MeltingRecipe;

/**
 * Pairs every melting recipe with every cast its metal fits, for {@link CasterDisplay}. Items that melt
 * into the same amount of the same metal share a page, which keeps this near six thousand pages without
 * other mods where the bare product would be eight.
 */
final class CasterRows {
    /** What the Caster's input holds at most, so a pattern that needs more could never be ordered. */
    private static final int MOST_ITEMS = 576;

    private record Melt(Fluid fluid, int amount, boolean ore, boolean processedOre, Optional<MeltingRecipe.Byproduct> byproduct) {}

    static List<CasterDisplay> build(List<MeltingRecipes.Won> melts, List<CastingRecipe> casting) {
        Map<Fluid, List<CastingRecipe>> byFluid = new IdentityHashMap<>();
        for (CastingRecipe recipe : casting) {
            if (CasterRecipes.isAllowed(recipe)) {
                addBest(byFluid.computeIfAbsent(recipe.fluid().orElseThrow(), fluid -> new ArrayList<>()), recipe);
            }
        }
        Map<Melt, List<ItemStack>> inputs = new LinkedHashMap<>();
        Map<Melt, MeltingRecipe> recipes = new LinkedHashMap<>();
        for (MeltingRecipes.Won won : melts) {
            MeltingRecipe recipe = won.recipe();
            Melt melt = new Melt(recipe.fluid(), recipe.amount(), recipe.ore(), recipe.processedOre(), recipe.byproduct());
            inputs.computeIfAbsent(melt, key -> new ArrayList<>()).addAll(won.inputs());
            recipes.putIfAbsent(melt, recipe);
        }
        List<CasterDisplay> displays = new ArrayList<>();
        recipes.forEach((melt, recipe) -> {
            for (CastingRecipe cast : byFluid.getOrDefault(melt.fluid(), List.of())) {
                add(displays, inputs.get(melt), recipe, cast, byFluid);
            }
        });
        return displays;
    }

    private static void add(List<CasterDisplay> displays, List<ItemStack> inputs, MeltingRecipe melting, CastingRecipe cast,
            Map<Fluid, List<CastingRecipe>> byFluid) {
        List<CastingRecipe> castings = new ArrayList<>(List.of(cast));
        if (melting.byproduct().isPresent()) {
            Optional<CastingRecipe> second = byFluid.getOrDefault(melting.byproduct().get().fluid(), List.of()).stream()
                    .filter(other -> sameCast(cast, other)).findFirst();
            if (second.isEmpty()) {
                return; // the Caster turns the item away, see CasterRecipes#canCast
            }
            castings.add(second.get());
        }
        // Melting an ingot to cast the same ingot helps nobody.
        List<ItemStack> useful = inputs.stream()
                .filter(input -> !ItemStack.isSameItemSameComponents(input, cast.result())).toList();
        CasterDisplay display = new CasterDisplay(useful, melting, castings);
        if (!useful.isEmpty() && Arrays.stream(SmelteryCore.values()).map(display::counts)
                .allMatch(counts -> counts.inputCount() <= MOST_ITEMS
                        && counts.outputs().stream().allMatch(output -> output.getCount() <= MOST_ITEMS))) {
            displays.add(display);
        }
    }

    /** Where two recipes take the same cast and metal only the one with the higher priority is ever cast. */
    private static void addBest(List<CastingRecipe> recipes, CastingRecipe recipe) {
        for (int index = 0; index < recipes.size(); index++) {
            if (sameCast(recipes.get(index), recipe)) {
                if (recipe.priority() > recipes.get(index).priority()) {
                    recipes.set(index, recipe);
                }
                return;
            }
        }
        recipes.add(recipe);
    }

    private static boolean sameCast(CastingRecipe one, CastingRecipe other) {
        return one.station() == other.station()
                && (one.cast().isEmpty() ? other.cast().isEmpty() : other.cast().isPresent()
                        && Arrays.stream(IngredientStacks.of(one.cast().get())).anyMatch(other.cast().get()));
    }

    private CasterRows() {}
}
