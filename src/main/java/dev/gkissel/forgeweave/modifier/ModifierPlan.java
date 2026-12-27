package dev.gkissel.forgeweave.modifier;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

import net.minecraft.core.HolderLookup;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

import dev.gkissel.forgeweave.api.modifier.Modifier;
import dev.gkissel.forgeweave.config.ForgeweaveConfig;
import dev.gkissel.forgeweave.jei.IngredientStacks;

/**
 * Whether a list of planned modifiers can go on a tool, all of them (issue #1562). The planner asks on
 * the client, and the server asks again before it believes a plan.
 *
 * <p>There are no rules here. Every level is put through {@link ModifierApplication#resolveOne}, the call
 * the Tool Station makes, with exactly the reagents it costs. What the station refuses, the plan refuses
 * with the same message, and what the station would build is {@link Result#built}. A plan is one
 * loadout, so it also refuses what the station refuses to take in one craft: a modifier next to the one
 * that takes its place ({@link ModifierReplacement#wastes}).
 *
 * <p>The order a player applies things in matters: Extra Modifier has to go on before the modifier that
 * needs its slot, and Creative Flight after Elytra Flight. {@link #check} looks for an order that works
 * and prefers the plan's own, because the order also moves the numbers a little.
 */
public final class ModifierPlan {

    /**
     * What came of one planned modifier.
     *
     * @param level the level it got to, below what was planned when {@code problem} is set
     * @param problem why it went no further, or empty when it is all there
     */
    public record Step(PlannedModifier planned, int level, Optional<Component> problem) {}

    /**
     * @param built the tool with everything on it that fits
     * @param steps one per planned modifier, in an order that works at the station
     */
    public record Result(ItemStack built, List<Step> steps) {
        public boolean possible() {
            return steps.stream().allMatch(step -> step.problem().isEmpty());
        }

        public Optional<Step> step(Identifier id) {
            return steps.stream().filter(step -> step.planned().id().equals(id)).findFirst();
        }

        public Optional<Component> problem(Identifier id) {
            return step(id).flatMap(Step::problem);
        }
    }

    /**
     * Checks {@code planned} against {@code tool}, which for a plan is a freshly built one. Its slots are
     * then the ones a new piece has, and the slots a piece earns by leveling up never count.
     */
    public static Result check(HolderLookup.Provider registries, ItemStack tool, List<PlannedModifier> planned) {
        if (planned.isEmpty()) {
            return new Result(tool, List.of());
        }
        Result asPlanned = run(registries, tool, planned, false);
        if (asPlanned.possible()) {
            return asPlanned;
        }
        // Whatever adds slots goes first, so the rest can use them.
        List<PlannedModifier> slotsFirst = planned.stream()
                .sorted(Comparator.comparing((PlannedModifier modifier) -> !addsSlots(modifier))).toList();
        Result reordered = run(registries, tool, slotsFirst, false);
        if (reordered.possible()) {
            return reordered;
        }
        // One level of each at a time, for a modifier that only fits before another one is finished.
        Result byLevel = run(registries, tool, slotsFirst, true);
        return byLevel.possible() ? byLevel : reordered;
    }

    /** Whether {@code tool} already has all of {@code planned}. */
    public static boolean has(HolderLookup.Provider registries, ItemStack tool, PlannedModifier planned) {
        ModifierEntry entry = ForgeweaveModifiers.entry(tool, planned.id());
        int cap = ModifierCost.recipesOf(registries, planned.id()).stream().mapToInt(ModifierRecipe::maxLevel).max()
                .orElse(Integer.MAX_VALUE);
        return entry != null && entry.level() >= Math.min(planned.units(), cap);
    }

    /** Every modifier the station can put on {@code tool}, whatever else is on it. */
    public static List<Identifier> fitting(HolderLookup.Provider registries, ItemStack tool) {
        return ModifierApplication.loadedRecipes(registries).stream()
                .map(ModifierRecipe::modifier)
                .distinct()
                .filter(id -> !ForgeweaveModifiers.RECIPE_MARKERS.contains(id))
                .filter(id -> {
                    Modifier modifier = ForgeweaveModifiers.get(id);
                    return modifier == null || ModifierApplication.acceptsToolShape(registries, modifier, tool);
                })
                .toList();
    }

    /**
     * What to plan to get a tool like {@code tool}: the modifiers a station put there, in the order they
     * went on. A level that is only part full counts as whole. A modifier that had to go on first and gave up
     * its place is planned again, as elytra flight is for creative flight. Embossing, Fortified and levels from a
     * fusion craft are left out, because no reagent at the station buys them.
     */
    public static List<PlannedModifier> of(ItemStack tool) {
        List<PlannedModifier> planned = new ArrayList<>();
        for (ModifierEntry entry : ForgeweaveModifiers.of(tool)) {
            int units = entry.level() - ModifierApplication.fusedLevel(tool, entry.id());
            if (units > 0 && !Embossing.isEmbossment(entry.id()) && !Fortification.isFortification(entry.id())) {
                for (Identifier first : ModifierReplacement.neededFirst(entry.id())) {
                    if (ForgeweaveModifiers.entry(tool, first) == null) {
                        planned.add(new PlannedModifier(first, 1));
                    }
                }
                planned.add(new PlannedModifier(entry.id(), ForgeweaveModifiers.displayLevel(entry.id(), units)));
            }
        }
        return List.copyOf(planned);
    }

    /** The slots that taking {@code id} from {@code level} to the next one costs, below 0 when it adds some. */
    public static int slotCost(Identifier id, int level) {
        return level == 0 ? netSlots(id, new PlannedModifier(id, 1).units())
                : netSlots(id, new PlannedModifier(id, level + 1).units())
                        - netSlots(id, new PlannedModifier(id, level).units());
    }

    private static int netSlots(Identifier id, int units) {
        Modifier modifier = ForgeweaveModifiers.get(id);
        return ForgeweaveModifiers.occupiedSlots(id, units) - (modifier == null ? 0 : modifier.bonusSlots(units));
    }

    private static boolean addsSlots(PlannedModifier planned) {
        return netSlots(planned.id(), planned.units()) < 0;
    }

    /** One try at an order. Goes round again for whatever was refused until a whole round adds nothing. */
    private static Result run(HolderLookup.Provider registries, ItemStack tool, List<PlannedModifier> order,
            boolean levelByLevel) {
        ItemStack current = tool;
        int[] reached = new int[order.size()];
        List<Identifier> ids = order.stream().map(PlannedModifier::id).toList();
        List<Optional<Component>> wasted = ids.stream().map(id -> ModifierApplication.wasted(ids, id)).toList();
        List<Optional<Component>> problems = new ArrayList<>(wasted);
        List<Integer> applied = new ArrayList<>();
        boolean moved = true;
        while (moved) {
            moved = false;
            for (int i = 0; i < order.size(); i++) {
                if (wasted.get(i).isPresent()) {
                    continue;
                }
                PlannedModifier planned = order.get(i);
                int goal = levelByLevel ? Math.min(planned.level(), reached[i] + 1) : planned.level();
                while (reached[i] < goal) {
                    Raised raised = raise(registries, current, new PlannedModifier(planned.id(), reached[i] + 1));
                    problems.set(i, raised.problem());
                    if (raised.problem().isPresent()) {
                        break;
                    }
                    current = raised.tool();
                    if (reached[i]++ == 0) {
                        applied.add(i);
                    }
                    moved = true;
                }
            }
        }
        // The station's own last touch: silky's Silk Touch and wind burst's enchantment.
        if (current != tool) {
            GrantedEnchantments.grantFromModifiers(registries, current);
        }
        for (int i = 0; i < order.size(); i++) {
            if (!applied.contains(i)) {
                applied.add(i);
            }
        }
        List<Step> steps = applied.stream()
                .map(i -> new Step(order.get(i), reached[i], problems.get(i))).toList();
        return new Result(current, steps);
    }

    private record Raised(ItemStack tool, Optional<Component> problem) {}

    /** {@code tool} with one modifier brought up to {@code wanted}'s level, or the station's refusal. */
    private static Raised raise(HolderLookup.Provider registries, ItemStack tool, PlannedModifier wanted) {
        List<ModifierRecipe> recipes = ModifierCost.recipesOf(registries, wanted.id());
        if (recipes.isEmpty()) {
            return new Raised(tool, Optional.of(Component.translatable("gui.forgeweave.modifier.unavailable")));
        }
        if (!ForgeweaveConfig.enabled(ForgeweaveConfig.MODIFIERS)) {
            return new Raised(tool, Optional.of(Component.translatable("gui.forgeweave.modifier.modifiers_disabled")));
        }
        ModifierEntry entry = ForgeweaveModifiers.entry(tool, wanted.id());
        int from = entry == null ? 0 : entry.level();
        int cap = recipes.stream().mapToInt(ModifierRecipe::maxLevel).max().getAsInt();
        // The last level can hold fewer units than the others, so aim no higher than the cap. Past the
        // cap, ask for one unit more and let the station say that it is full.
        int before = new PlannedModifier(wanted.id(), wanted.level()).units()
                - new PlannedModifier(wanted.id(), 1).units();
        int to = before >= cap ? from + 1 : Math.min(wanted.units(), cap);
        ItemStack current = tool;
        List<ModifierCost> steps = ModifierCost.steps(registries, wanted.id(), from, to);
        if (steps.isEmpty() && from < to) {
            steps = List.of(new ModifierCost(List.of(recipes.get(recipes.size() - 1)), from, to));
        }
        for (ModifierCost step : steps) {
            ModifierApplication.Outcome outcome = apply(registries, current, step);
            if (outcome.output().isEmpty()) {
                return new Raised(tool, Optional.ofNullable(outcome.rejection()));
            }
            current = outcome.output();
        }
        // Slots can run out part of the way through a level. Asking again gets the reason in words.
        ModifierEntry now = ForgeweaveModifiers.entry(current, wanted.id());
        if (now != null && now.level() < to) {
            ModifierApplication.Outcome rest = apply(registries, current,
                    new ModifierCost(steps.get(steps.size() - 1).recipes(), now.level(), to));
            if (rest.output().isEmpty()) {
                return new Raised(tool, Optional.ofNullable(rest.rejection()));
            }
            current = rest.output();
        }
        return new Raised(current, Optional.empty());
    }

    /** Hands the station's own code the reagents {@code step} costs. */
    private static ModifierApplication.Outcome apply(HolderLookup.Provider registries, ItemStack tool,
            ModifierCost step) {
        ModifierRecipe recipe = step.recipes().get(0);
        List<ItemStack> loaded = new ArrayList<>();
        int units = step.to() - step.from();
        List<ModifierRecipe.Reagent> reagents = recipe.requireAllReagents() ? recipe.reagents()
                : List.of(recipe.reagents().get(0));
        int[] available = new int[reagents.size()];
        int[] unitsPerItem = new int[reagents.size()];
        for (int i = 0; i < reagents.size(); i++) {
            ModifierRecipe.Reagent reagent = reagents.get(i);
            unitsPerItem[i] = reagent.units();
            available[i] = recipe.requireAllReagents() ? reagent.units() * units
                    : Math.ceilDiv(units, reagent.units()) * recipe.cost();
            ItemStack[] items = IngredientStacks.of(reagent.ingredient());
            loaded.add(items.length == 0 ? ItemStack.EMPTY : items[0].copyWithCount(available[i]));
        }
        return ModifierApplication.resolveOne(registries, recipe, tool, loaded, available, unitsPerItem);
    }

    private ModifierPlan() {}
}
