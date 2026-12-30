package dev.gkissel.forgeweave.gametest;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.IntStream;

import net.minecraft.core.RegistryAccess;
import dev.gkissel.forgeweave.gametest.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

import dev.gkissel.forgeweave.gametest.GameTestHolder;
import dev.gkissel.forgeweave.gametest.PrefixGameTestTemplate;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.api.modifier.Modifier;
import dev.gkissel.forgeweave.client.book.ModifyPageContent;
import dev.gkissel.forgeweave.compat.apotheosis.ApotheosisSockets;
import dev.gkissel.forgeweave.item.ForgeweaveDataComponents;
import dev.gkissel.forgeweave.jei.ModifierPreview;
import dev.gkissel.forgeweave.menu.ToolAssemblyRecipes;
import dev.gkissel.forgeweave.modifier.ForgeweaveModifiers;
import dev.gkissel.forgeweave.modifier.Fortification;
import dev.gkissel.forgeweave.modifier.ModifierApplication;
import dev.gkissel.forgeweave.modifier.ModifierCost;
import dev.gkissel.forgeweave.modifier.ModifierEntry;
import dev.gkissel.forgeweave.modifier.ModifierLevelCost;
import dev.gkissel.forgeweave.modifier.ModifierRecipe;
import dev.gkissel.forgeweave.modifier.PlannedModifier;

/**
 * The amounts JEI, EMI and the guide book show, paid in at the station for every modifier recipe that is
 * loaded. A recipe added later, here or by a datapack in the test run, is checked without touching this.
 */
@GameTestHolder(Forgeweave.MODID)
@PrefixGameTestTemplate(false)
public class ModifierLevelCostGameTests {
    private static final int PLENTY_OF_SLOTS = 1000;

    @GameTest(template = "empty")
    public static void everyAmountShownBuysExactlyTheLevelItNames(GameTestHelper helper) {
        RegistryAccess registries = helper.getLevel().registryAccess();
        List<String> wrong = new ArrayList<>();
        int paid = 0;
        for (ModifierRecipe recipe : stationRecipes(registries)) {
            for (ModifierLevelCost page : ModifierLevelCost.of(registries, recipe)) {
                for (int level : new HashSet<>(List.of(page.firstLevel(), page.lastLevel()))) {
                    for (int way = 0; way < page.ways(); way++) {
                        paid++;
                        problem(registries, page, level, page.way(way)).ifPresent(wrong::add);
                    }
                }
            }
        }
        helper.assertTrue(wrong.isEmpty(), wrong.size() + " of " + paid + " amounts are wrong: " + wrong);
        helper.assertTrue(paid > 50, "only " + paid + " amounts were checked");
        helper.succeed();
    }

    /** A level no page names, or a reagent no page shows, is a cost the player never gets to see. */
    @GameTest(template = "empty")
    public static void everyLevelAndEveryReagentIsShown(GameTestHelper helper) {
        RegistryAccess registries = helper.getLevel().registryAccess();
        List<ModifierRecipe> recipes = stationRecipes(registries);
        for (ModifierRecipe recipe : recipes) {
            Identifier id = recipe.modifier();
            List<ModifierLevelCost> pages = ModifierLevelCost.of(registries, recipe);
            for (ModifierRecipe.Reagent reagent : recipe.reagents()) {
                helper.assertTrue(pages.stream().flatMap(page -> page.slots().stream()).flatMap(List::stream)
                        .anyMatch(reagent.ingredient()), id + " never shows " + reagent.ingredient().items().toList());
            }
            Set<Integer> levels = new HashSet<>();
            recipes.stream().filter(other -> other.modifier().equals(id))
                    .flatMap(other -> ModifierLevelCost.of(registries, other).stream())
                    .forEach(page -> IntStream.rangeClosed(page.firstLevel(), page.lastLevel()).forEach(levels::add));
            int cap = ModifierCost.maxLevel(registries, id);
            helper.assertTrue(levels.size() == cap && pages.stream().allMatch(page -> page.levelCap() == cap),
                    id + " goes to level " + cap + ", and the pages have " + pages);
        }
        helper.succeed();
    }

    /** The result slot has the tool of the input slot with the page's level on it, and nothing else differs. */
    @GameTest(template = "empty")
    public static void theResultIsTheSameToolWithTheModifierOn(GameTestHelper helper) {
        RegistryAccess registries = helper.getLevel().registryAccess();
        for (ModifierRecipe recipe : stationRecipes(registries)) {
            for (ModifierLevelCost page : ModifierLevelCost.of(registries, recipe)) {
                ModifierPreview preview = ModifierPreview.of(page, registries);
                helper.assertTrue(!preview.before().isEmpty() && preview.before().size() == preview.after().size(),
                        recipe.modifier() + " shows " + preview);
                for (int i = 0; i < preview.before().size(); i++) {
                    ItemStack before = preview.before().get(i);
                    ItemStack after = preview.after().get(i);
                    helper.assertTrue(before.is(after.getItem()), before + " turns into " + after);
                    helper.assertTrue(ForgeweaveModifiers.of(before).isEmpty(), before + " already has a modifier");
                    helper.assertValueEqual(ForgeweaveModifiers.of(after),
                            List.of(new ModifierEntry(recipe.modifier(), unitsAt(recipe, page.firstLevel()))),
                            "the modifiers on " + after);
                    helper.assertTrue(after.has(ForgeweaveDataComponents.TOOL_STATS.get())
                            || after.has(ForgeweaveDataComponents.ARMOR_STATS.get()), after + " is not a built tool");
                }
            }
        }
        helper.succeed();
    }

    /** The registry hands the recipes over in any order, and a player reads them level by level. */
    @GameTest(template = "empty")
    public static void theLevelsOfAModifierStandInOrder(GameTestHelper helper) {
        RegistryAccess registries = helper.getLevel().registryAccess();
        List<ModifierRecipe> recipes = new ArrayList<>(stationRecipes(registries));
        Collections.reverse(recipes);
        List<ModifierLevelCost> pages = ModifierLevelCost.ofAll(registries, recipes);
        for (int i = 1; i < pages.size(); i++) {
            ModifierLevelCost before = pages.get(i - 1);
            ModifierLevelCost page = pages.get(i);
            boolean same = before.recipe().modifier().equals(page.recipe().modifier());
            helper.assertTrue(!same || before.firstLevel() <= page.firstLevel(), page + " comes after " + before);
        }
        helper.assertValueEqual(pages.stream().map(page -> page.recipe().modifier()).distinct().count(),
                (long) recipes.stream().map(ModifierRecipe::modifier).distinct().toList().size(), "the modifiers shown");
        helper.succeed();
    }

    /** The planner words its costs from ModifierCost. For one level it has to name the same amount. */
    @GameTest(template = "empty")
    public static void thePlannerAsksForTheAmountShown(GameTestHelper helper) {
        RegistryAccess registries = helper.getLevel().registryAccess();
        for (ModifierRecipe recipe : stationRecipes(registries)) {
            for (ModifierLevelCost page : ModifierLevelCost.of(registries, recipe)) {
                int planned = ModifierCost.steps(registries, recipe.modifier(), unitsAt(recipe, page.firstLevel() - 1),
                                unitsAt(recipe, page.firstLevel())).stream()
                        .flatMap(step -> step.needs(recipe).stream()).mapToInt(ModifierCost.Need::count).sum();
                int shown = page.way(0).stream().mapToInt(ItemStack::getCount).sum();
                helper.assertValueEqual(shown, planned, recipe.modifier() + " level " + page.firstLevel());
            }
        }
        helper.succeed();
    }

    /** Fortification takes a sharpening kit beside its reagent, so the page has to show both. */
    @GameTest(template = "empty")
    public static void theFortificationPageFortifies(GameTestHelper helper) {
        RegistryAccess registries = helper.getLevel().registryAccess();
        ModifierRecipe recipe = registries.lookupOrThrow(ModifierRecipe.REGISTRY).stream()
                .filter(entry -> entry.modifier().equals(Fortification.RECIPE_ID)).findFirst().orElseThrow();
        ModifierLevelCost page = ModifierLevelCost.of(registries, recipe).getFirst();
        ItemStack pickaxe = built(registries, ToolAssemblyRecipes.BUILT_IN.get(0));

        helper.assertTrue(page.ways() > 10, "a kit of every material, got " + page.ways());
        ModifierPreview preview = ModifierPreview.of(page, registries);
        helper.assertTrue(preview.followsFirstSlot(page), "a tool for every kit, got " + preview.before().size());
        for (int way = 0; way < page.ways(); way++) {
            List<ItemStack> stacks = page.way(way);
            Optional<Fortification.Outcome> outcome = Fortification.resolve(registries, pickaxe, stacks);
            helper.assertTrue(outcome.isPresent() && !outcome.get().output().isEmpty(), stacks + " gave " + outcome);
            helper.assertTrue(ForgeweaveModifiers.of(preview.after().get(way))
                    .equals(ForgeweaveModifiers.of(outcome.get().output())), "the page shows another fortification for " + stacks);
        }
        helper.succeed();
    }

    /** What is wrong with paying {@code stacks} for {@code level}, or empty when they buy it and nothing is left over. */
    private static Optional<String> problem(RegistryAccess registries, ModifierLevelCost page, int level, List<ItemStack> stacks) {
        ModifierRecipe recipe = page.recipe();
        String what = recipe.modifier() + " level " + level + " for " + stacks;
        ItemStack tool = toolAt(registries, recipe, level - 1);
        ModifierApplication.Outcome outcome = ModifierApplication.resolve(registries, tool, stacks).orElse(null);
        if (outcome == null || outcome.output().isEmpty()) {
            return Optional.of(what + " is refused: " + (outcome == null ? "nothing" : outcome.rejection().getString()));
        }
        int target = unitsAt(recipe, level);
        int reached = units(outcome.output(), recipe);
        if (reached != target) {
            return Optional.of(what + " gives " + reached + " units, not " + target);
        }
        for (int slot = 0; slot < stacks.size(); slot++) {
            ItemStack stack = stacks.get(slot);
            if (outcome.used(slot) != stack.getCount()) {
                return Optional.of(what + " spends only " + outcome.used(slot) + " of slot " + slot);
            }
            if (stack.isEmpty()) {
                continue;
            }
            List<ItemStack> short1 = new ArrayList<>(stacks);
            short1.set(slot, stack.copyWithCount(stack.getCount() - 1));
            int withoutOne = ModifierApplication.resolve(registries, tool, short1)
                    .map(ModifierApplication.Outcome::output).filter(output -> !output.isEmpty())
                    .map(output -> units(output, recipe)).orElse(0);
            if (withoutOne >= target) {
                return Optional.of(what + " works with one less in slot " + slot);
            }
        }
        return Optional.empty();
    }

    /**
     * The loaded recipes that put levels on a tool. Sockets only work with Apotheosis installed, and a tag
     * no mod here fills, such as Rayward's lead, leaves a recipe nobody can pay for and nothing to show.
     */
    private static List<ModifierRecipe> stationRecipes(RegistryAccess registries) {
        return registries.lookupOrThrow(ModifierRecipe.REGISTRY).stream()
                .filter(recipe -> !ForgeweaveModifiers.RECIPE_MARKERS.contains(recipe.modifier()))
                .filter(recipe -> !recipe.modifier().equals(ApotheosisSockets.SOCKETED_ID) || ApotheosisSockets.enabled())
                .filter(recipe -> recipe.reagents().stream().allMatch(reagent -> reagent.ingredient().items().findAny().isPresent()))
                .toList();
    }

    /** A tool the recipe's modifier fits, with {@code level} full levels of it and room for more. */
    private static ItemStack toolAt(RegistryAccess registries, ModifierRecipe recipe, int level) {
        Modifier modifier = ForgeweaveModifiers.get(recipe.modifier());
        ItemStack tool = built(registries, ModifyPageContent.representativeEntry(registries,
                modifier == null ? new Modifier() {} : modifier));
        List<ModifierEntry> entries = new ArrayList<>();
        if (modifier != null && modifier.requiresElytraFlightFirst()) {
            entries.add(new ModifierEntry(ForgeweaveModifiers.ELYTRA_FLIGHT_ID, 1));
        }
        if (level > 0) {
            entries.add(new ModifierEntry(recipe.modifier(), unitsAt(recipe, level)));
        }
        tool.set(ForgeweaveDataComponents.MODIFIERS.get(), List.copyOf(entries));
        tool.set(ForgeweaveDataComponents.GRANTED_SLOTS.get(), PLENTY_OF_SLOTS);
        return tool;
    }

    private static ItemStack built(RegistryAccess registries, ToolAssemblyRecipes.Entry entry) {
        List<Identifier> materials = IntStream.range(0, entry.slotCount())
                .mapToObj(i -> ModifyPageContent.demoMaterial(entry.part(i).kind(), i)).toList();
        return ToolAssemblyRecipes.assemble(registries, entry, materials).orElseThrow();
    }

    private static int units(ItemStack tool, ModifierRecipe recipe) {
        ModifierEntry entry = ForgeweaveModifiers.entry(tool, recipe.modifier());
        return entry == null ? 0 : entry.level();
    }

    private static int unitsAt(ModifierRecipe recipe, int level) {
        return level == 0 ? 0 : Math.min(recipe.maxLevel(), new PlannedModifier(recipe.modifier(), level).units());
    }
}
