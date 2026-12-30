package dev.gkissel.forgeweave.modifier;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import net.minecraft.core.HolderLookup;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;

import dev.gkissel.forgeweave.api.modifier.Modifier;
import dev.gkissel.forgeweave.jei.IngredientStacks;

/**
 * What it takes to raise one modifier, read off the loaded {@link ModifierRecipe}s (issue #1562), so a
 * datapack that changes a recipe changes the planner too.
 *
 * <p>Most modifiers are one step with one recipe. Extra Modifier is one step that either of two recipes
 * can pay for. Surgebound is five steps, one crystal each.
 *
 * @param recipes the recipes that can pay for this step. Any one of them will do.
 * @param from the units the tool has before the step
 * @param to the units it has after
 */
public record ModifierCost(List<ModifierRecipe> recipes, int from, int to) {

    /**
     * One thing to bring.
     *
     * @param forms the reagents that count, the one the amount is given in first. Redstone and its block
     *     are two forms of one thing.
     * @param count how many of the first form
     */
    public record Need(List<ModifierRecipe.Reagent> forms, int count) {

        /** The item the amount is counted in, or empty when its tag holds nothing here. */
        public ItemStack icon() {
            ItemStack[] items = IngredientStacks.of(forms.get(0).ingredient());
            return items.length == 0 ? ItemStack.EMPTY : items[0];
        }

        /** Whether other items do as well, such as any fish for Fins. */
        public boolean anyOf() {
            return IngredientStacks.of(forms.get(0).ingredient()).length > 1;
        }

        /** How much of this {@code stacks} hold, in items of the first form. */
        public int held(Iterable<ItemStack> stacks) {
            long units = 0;
            for (ItemStack stack : stacks) {
                for (ModifierRecipe.Reagent form : forms) {
                    if (!stack.isEmpty() && form.ingredient().test(stack)) {
                        units += (long) stack.getCount() * form.units();
                        break;
                    }
                }
            }
            return (int) Math.min(Integer.MAX_VALUE, units / forms.get(0).units());
        }
    }

    /**
     * The steps from {@code from} units of {@code modifier} to {@code to}. It stops short when no recipe
     * goes further, and is empty when nothing here applies {@code modifier} at all.
     */
    public static List<ModifierCost> steps(HolderLookup.Provider registries, Identifier modifier, int from,
            int to) {
        return steps(recipesOf(registries, modifier), modifier, from, to);
    }

    /** {@link #steps(HolderLookup.Provider, Identifier, int, int)} over {@code recipes}, all of them {@code modifier}'s. */
    static List<ModifierCost> steps(List<ModifierRecipe> recipes, Identifier modifier, int from, int to) {
        Modifier behavior = ForgeweaveModifiers.get(modifier);
        List<ModifierCost> steps = new ArrayList<>();
        int at = from;
        while (at < to) {
            int current = at;
            List<ModifierRecipe> open = recipes.stream()
                    .filter(recipe -> recipe.maxLevel() > current)
                    .filter(recipe -> behavior == null
                            || behavior.outOfOrderRefusal(current, recipe.maxLevel()).isEmpty())
                    .toList();
            if (open.isEmpty()) {
                break;
            }
            int end = Math.min(to, open.stream().mapToInt(ModifierRecipe::maxLevel).min().getAsInt());
            steps.add(new ModifierCost(open, at, end));
            at = end;
        }
        return List.copyOf(steps);
    }

    /** The loaded recipes that put {@code modifier} on a tool. */
    static List<ModifierRecipe> recipesOf(HolderLookup.Provider registries, Identifier modifier) {
        return ModifierApplication.loadedRecipes(registries).stream()
                .filter(recipe -> recipe.modifier().equals(modifier)
                        && !ForgeweaveModifiers.RECIPE_MARKERS.contains(modifier))
                .toList();
    }

    /** The highest level a player can read on {@code modifier}, or 0 when no loaded recipe applies it. */
    public static int maxLevel(HolderLookup.Provider registries, Identifier modifier) {
        return recipesOf(registries, modifier).stream().mapToInt(ModifierRecipe::maxLevel).max().stream()
                .map(units -> ForgeweaveModifiers.displayLevel(modifier, units)).findFirst().orElse(0);
    }

    /** Everything {@code recipe} asks for to pay for this step, all of it needed. */
    public List<Need> needs(ModifierRecipe recipe) {
        int units = to - from;
        if (!recipe.requireAllReagents()) {
            int perItem = recipe.reagents().get(0).units();
            return List.of(new Need(recipe.reagents(), Math.ceilDiv(units, perItem) * recipe.cost()));
        }
        // Glowing lists glowstone dust twice, once per slot. Whoever goes to fetch it wants one line.
        List<Need> needs = new ArrayList<>();
        for (ModifierRecipe.Reagent reagent : recipe.reagents()) {
            int count = reagent.units() * units;
            Ingredient wanted = reagent.ingredient();
            Optional<Need> same = needs.stream()
                    .filter(need -> need.forms().get(0).ingredient().equals(wanted)).findFirst();
            same.ifPresent(needs::remove);
            needs.add(new Need(List.of(new ModifierRecipe.Reagent(wanted, 1)),
                    count + same.map(Need::count).orElse(0)));
        }
        return List.copyOf(needs);
    }
}
