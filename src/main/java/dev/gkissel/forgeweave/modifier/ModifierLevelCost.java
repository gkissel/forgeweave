package dev.gkissel.forgeweave.modifier;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.stream.Collectors;

import net.minecraft.core.HolderLookup;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/**
 * How many of each reagent one level of a modifier takes, laid out in the Tool Station's five free
 * slots. JEI, EMI and the guide book all draw this, so they cannot disagree. The amounts come from
 * {@link ModifierCost}, which the tool planner and the station's own checks use too.
 *
 * <p>A recipe gets one of these per run of levels that cost the same: haste is one ("per level"), and
 * a recipe whose levels cost 60, 120 and 180 units is three.
 *
 * @param firstLevel the first level this buys, or 0 when the recipe has no levels to buy
 * @param lastLevel the last level that costs the same
 * @param levelCap the highest level any loaded recipe takes the modifier to, or 0 for no levels
 * @param slots what goes in each slot. Every stack in a slot's list is one alternative, with its own
 *     count, and an empty stack means the slot stays empty for that alternative.
 * @param together whether the alternatives of all slots belong together by position, so that the
 *     second entry of every slot is one way to pay. Otherwise each slot has alternatives of its own.
 */
public record ModifierLevelCost(ModifierRecipe recipe, int firstLevel, int lastLevel, int levelCap,
        List<List<ItemStack>> slots, boolean together) {

    /** The Tool Station's free slots, which is all a reagent can go in. */
    public static final int STATION_SLOTS = 5;

    private static final String KEY = "jei.category.forgeweave.modifier_application.";

    /** From here on a count is shortened to fit its slot, and the tooltip has the exact one. */
    private static final int FIRST_SHORTENED = 1000;

    /**
     * The pages of all {@code recipes}. A modifier's pages stand together, lowest level first: the recipes
     * for Surgebound's levels come out of the registry in any order.
     */
    public static List<ModifierLevelCost> ofAll(HolderLookup.Provider registries, List<ModifierRecipe> recipes) {
        return recipes.stream().flatMap(recipe -> of(registries, recipe).stream())
                .collect(Collectors.groupingBy(page -> page.recipe().modifier(), LinkedHashMap::new, Collectors.toList()))
                .values().stream()
                .flatMap(pages -> pages.stream().sorted(Comparator.comparingInt(ModifierLevelCost::firstLevel))).toList();
    }

    /** Every page {@code recipe} needs, in level order. Empty when no level can be bought with it here. */
    public static List<ModifierLevelCost> of(HolderLookup.Provider registries, ModifierRecipe recipe) {
        if (recipe.modifier().equals(Fortification.RECIPE_ID)) {
            // Fortification#resolve takes one kit and one of every reagent, whatever the recipe's numbers say.
            List<List<ItemStack>> slots = new ArrayList<>();
            List<ItemStack> kits = Fortification.kits(registries);
            if (!kits.isEmpty()) {
                slots.add(kits);
            }
            recipe.reagents().forEach(reagent -> slots.add(items(reagent, 1)));
            return List.of(new ModifierLevelCost(recipe, 0, 0, 0, List.copyOf(slots), false));
        }
        if (ForgeweaveModifiers.RECIPE_MARKERS.contains(recipe.modifier())) {
            // Overslime and an Apotheosis gem: one item does something by itself.
            List<ItemStack> single = recipe.reagents().stream().flatMap(reagent -> items(reagent, 1).stream()).toList();
            return List.of(new ModifierLevelCost(recipe, 0, 0, 0, List.of(single), true));
        }
        return of(ModifierCost.recipesOf(registries, recipe.modifier()), recipe);
    }

    /** {@link #of(HolderLookup.Provider, ModifierRecipe)} given every recipe of the same modifier. */
    static List<ModifierLevelCost> of(List<ModifierRecipe> all, ModifierRecipe recipe) {
        int cap = all.stream().mapToInt(ModifierLevelCost::levels).max().orElse(0);
        List<ModifierLevelCost> pages = new ArrayList<>();
        int pageUnits = 0;
        // PlannedModifier's bound: a datapack may name a level cap in the billions.
        for (int level = 1; level <= Math.min(levels(recipe), PlannedModifier.MAX_LEVEL); level++) {
            List<ModifierCost> steps = ModifierCost
                    .steps(all, recipe.modifier(), unitsAt(recipe, level - 1), unitsAt(recipe, level)).stream()
                    .filter(step -> step.recipes().contains(recipe)).toList();
            if (steps.isEmpty()) {
                continue; // another crystal buys this level, say
            }
            int units = steps.getLast().to() - steps.getFirst().from();
            ModifierLevelCost last = pages.isEmpty() ? null : pages.getLast();
            if (last != null && last.lastLevel == level - 1 && pageUnits == units) {
                pages.set(pages.size() - 1, new ModifierLevelCost(recipe, last.firstLevel, level, cap, last.slots, last.together));
                continue;
            }
            List<List<ItemStack>> slots = recipe.requireAllReagents()
                    ? recipe.reagents().stream().map(reagent -> items(reagent, reagent.units() * units)).toList()
                    : columns(recipe, units);
            if (!slots.isEmpty()) {
                pages.add(new ModifierLevelCost(recipe, level, level, cap, slots, !recipe.requireAllReagents()));
                pageUnits = units;
            }
        }
        return List.copyOf(pages);
    }

    /**
     * How many levels {@code recipe} goes up to. {@code cost_per_level} decides where it is set, except
     * for luck, whose levels are 60 units each on the tool ({@link ModifierApplication#grantLevel}).
     */
    private static int levels(ModifierRecipe recipe) {
        return ownSchedule(recipe) ? recipe.levelsReached(recipe.maxLevel())
                : ForgeweaveModifiers.displayLevel(recipe.modifier(), recipe.maxLevel());
    }

    /** The units a tool has when {@code level} is full. */
    private static int unitsAt(ModifierRecipe recipe, int level) {
        if (level == 0) {
            return 0;
        }
        int units = ownSchedule(recipe) ? recipe.costPerLevel().stream().limit(level).mapToInt(Integer::intValue).sum()
                : new PlannedModifier(recipe.modifier(), level).units();
        return Math.min(units, recipe.maxLevel());
    }

    private static boolean ownSchedule(ModifierRecipe recipe) {
        return !recipe.costPerLevel().isEmpty() && ForgeweaveModifiers.get(recipe.modifier()) != ForgeweaveModifiers.LUCK;
    }

    /** One column per slot, one row per reagent item that can pay for {@code units}. */
    private static List<List<ItemStack>> columns(ModifierRecipe recipe, int units) {
        List<List<ItemStack>> ways = new ArrayList<>();
        for (ModifierRecipe.Reagent reagent : recipe.reagents()) {
            if (reagent.units() > recipe.maxLevel()) {
                continue; // worth more than the whole modifier, so the station never takes it
            }
            for (ItemStack item : reagent.ingredient().getItems()) {
                ways.add(inStacks(payment(recipe, reagent, item, units)));
            }
        }
        int width = ways.stream().mapToInt(List::size).max().orElse(0);
        List<List<ItemStack>> columns = new ArrayList<>();
        for (int slot = 0; slot < width; slot++) {
            int column = slot;
            columns.add(ways.stream().map(way -> column < way.size() ? way.get(column) : ItemStack.EMPTY).toList());
        }
        return List.copyOf(columns);
    }

    /**
     * {@code units} paid in {@code item}, with smaller reagents making up what whole items cannot: 50
     * units of haste are 5 redstone blocks and 5 redstone. When nothing makes up the rest, one item more.
     */
    private static List<ItemStack> payment(ModifierRecipe recipe, ModifierRecipe.Reagent reagent, ItemStack item, int units) {
        List<ItemStack> parts = new ArrayList<>();
        int left = units % reagent.units();
        if (left < units) {
            parts.add(item.copyWithCount(units / reagent.units() * recipe.cost()));
            for (ModifierRecipe.Reagent smaller : recipe.reagents().stream()
                    .filter(other -> other.units() < reagent.units() && other.ingredient().getItems().length > 0)
                    .sorted(Comparator.comparingInt(ModifierRecipe.Reagent::units).reversed()).toList()) {
                if (left >= smaller.units()) {
                    parts.add(smaller.ingredient().getItems()[0].copyWithCount(left / smaller.units() * recipe.cost()));
                    left %= smaller.units();
                }
            }
        }
        return left == 0 && parts.size() <= STATION_SLOTS ? parts : List.of(item.copyWithCount(Math.ceilDiv(units, reagent.units()) * recipe.cost()));
    }

    /** {@code parts} as stacks a slot can hold, or as they are when that takes more slots than there are. */
    private static List<ItemStack> inStacks(List<ItemStack> parts) {
        if (parts.stream().mapToInt(part -> Math.ceilDiv(part.getCount(), part.getMaxStackSize())).sum() > STATION_SLOTS) {
            return parts;
        }
        List<ItemStack> stacks = new ArrayList<>();
        for (ItemStack part : parts) {
            for (int left = part.getCount(); left > 0; left -= part.getMaxStackSize()) {
                stacks.add(part.copyWithCount(Math.min(left, part.getMaxStackSize())));
            }
        }
        return stacks;
    }

    private static List<ItemStack> items(ModifierRecipe.Reagent reagent, int count) {
        return Arrays.stream(reagent.ingredient().getItems()).map(item -> item.copyWithCount(count)).toList();
    }

    /** The units of the modifier a tool has once {@link #firstLevel} is full, 0 when there are no levels. */
    public int unitsReached() {
        return unitsAt(recipe, firstLevel);
    }

    /** How many alternatives there are to cycle through. */
    public int ways() {
        return slots.stream().mapToInt(List::size).max().orElse(0);
    }

    /** The stacks of alternative {@code way}, one per slot, empty ones included. */
    public List<ItemStack> way(int way) {
        return slots.stream().map(slot -> slot.isEmpty() ? ItemStack.EMPTY : slot.get(way % slot.size())).toList();
    }

    /** Whether the station's slots can hold all of {@code stacks} at once. */
    public static boolean fits(List<ItemStack> stacks) {
        return stacks.size() <= STATION_SLOTS
                && stacks.stream().allMatch(stack -> stack.getCount() <= stack.getMaxStackSize());
    }

    /**
     * What the amounts are for, as short lines: "per level", or the levels they buy when others cost
     * something else. Empty for a modifier with one level, where there is nothing to tell apart.
     */
    public List<Component> levelLines() {
        if (levelCap <= 1) {
            return List.of();
        }
        if (firstLevel == 1 && lastLevel == Math.min(levelCap, PlannedModifier.MAX_LEVEL)) {
            return List.of(Component.translatable(KEY + "per_level"));
        }
        return firstLevel == lastLevel ? List.of(Component.translatable(KEY + "one_level", firstLevel))
                : List.of(Component.translatable(KEY + "per_level"),
                        Component.translatable(KEY + "levels", firstLevel, lastLevel));
    }

    /**
     * "Level cap: 5". For an overslime refill, which has no levels, how much the item in the first slot
     * gives back.
     */
    public List<Component> capLine(ItemStack shown) {
        if (levelCap > 0) {
            return List.of(Component.translatable(KEY + "level_cap", levelCap));
        }
        ModifierRecipe.Reagent refill = recipe.modifier().equals(OverslimeRefill.ID) ? recipe.reagentFor(shown) : null;
        return refill == null ? List.of() : List.of(Component.translatable(KEY + "restores", refill.units()));
    }

    /** {@code 1.2k} for 1250 and {@code 12k} for 12500, rounded down. */
    public static String shortCount(int count) {
        int unit = count < 1_000_000 ? 1000 : 1_000_000;
        String suffix = unit == 1000 ? "k" : "M";
        int tenths = count / (unit / 10);
        return tenths >= 100 || tenths % 10 == 0 ? tenths / 10 + suffix : tenths / 10 + "." + tenths % 10 + suffix;
    }

    /** The tooltip line with the exact amount, for a count {@link #shortCount} cut short. */
    public static List<Component> exactLine(ItemStack stack) {
        return isShortened(stack) ? List.of(Component.translatable(KEY + "exact_count", stack.getCount()))
                : List.of();
    }

    public static boolean isShortened(ItemStack stack) {
        return stack.getCount() >= FIRST_SHORTENED;
    }
}
