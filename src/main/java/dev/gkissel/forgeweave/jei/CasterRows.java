package dev.gkissel.forgeweave.jei;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;

import net.minecraft.tags.TagKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;

import net.neoforged.neoforge.fluids.FluidStack;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.block.SmelteryCore;
import dev.gkissel.forgeweave.caster.CasterRecipes;
import dev.gkissel.forgeweave.casting.CastingRecipe;
import dev.gkissel.forgeweave.recipe.AlloyRecipe;
import dev.gkissel.forgeweave.recipe.MeltingRecipe;

/**
 * Pairs every melting recipe, or every alloy, with every cast its metal fits, for {@link CasterDisplay}. Items that melt
 * into the same amount of the same metal share a page, which keeps this near six thousand pages without
 * other mods where the bare product would be eight.
 */
final class CasterRows {
    /** What the Caster's input holds at most, so a pattern that needs more could never be ordered. */
    private static final int MOST_ITEMS = 576;
    /**
     * The tags a refined metal is under, by metal: {@code c:} ones, or Forgeweave's own for a mod that tags none
     * (issue #1482). Not every metal is in the tags above these.
     */
    private static final List<String> PLAIN_FORMS = List.of("ingots/", "nuggets/", "storage_blocks/", "gems/");
    static final String DUSTS = "dusts/";

    private record Melt(Fluid fluid, int amount, boolean ore, boolean processedOre, Optional<MeltingRecipe.Byproduct> byproduct) {}

    private static Map<Fluid, List<CastingRecipe>> byFluid(List<CastingRecipe> casting) {
        Map<Fluid, List<CastingRecipe>> byFluid = new IdentityHashMap<>();
        for (CastingRecipe recipe : casting) {
            if (CasterRecipes.isAllowed(recipe)) {
                addBest(byFluid.computeIfAbsent(recipe.fluid().orElseThrow(), fluid -> new ArrayList<>()), recipe);
            }
        }
        return byFluid;
    }

    /** Every group of items that melt into the same amount of the same metal. */
    private static List<CasterDisplay.Input> groups(List<MeltingRecipes.Won> melts) {
        Map<Melt, List<ItemStack>> inputs = new LinkedHashMap<>();
        Map<Melt, MeltingRecipe> recipes = new LinkedHashMap<>();
        for (MeltingRecipes.Won won : melts) {
            MeltingRecipe recipe = won.recipe();
            Melt melt = new Melt(recipe.fluid(), recipe.amount(), recipe.ore(), recipe.processedOre(), recipe.byproduct());
            inputs.computeIfAbsent(melt, key -> new ArrayList<>()).addAll(won.inputs());
            recipes.putIfAbsent(melt, recipe);
        }
        return recipes.entrySet().stream()
                .map(entry -> new CasterDisplay.Input(inputs.get(entry.getKey()), entry.getValue())).toList();
    }

    static List<CasterDisplay> build(List<MeltingRecipes.Won> melts, List<CastingRecipe> casting) {
        Map<Fluid, List<CastingRecipe>> byFluid = byFluid(casting);
        List<CasterDisplay> displays = new ArrayList<>();
        for (CasterDisplay.Input group : groups(melts)) {
            for (CastingRecipe cast : byFluid.getOrDefault(group.melting().fluid(), List.of())) {
                add(displays, group.items(), group.melting(), cast, byFluid);
            }
        }
        return displays;
    }

    /**
     * The Alloy Caster's pages. Every alloy and cast gets a page that starts from the refined metals and,
     * if any of them has an ore, one that starts from the ores.
     *
     * <p>A refined metal comes as ingots, nuggets or blocks, or as a gem. Of those the page takes the ones that need
     * the smallest order, and leaves out the shields and doors that melt into just as much. A fluid that is none of these, such as blood, comes from whatever melts into it.
     */
    static List<CasterDisplay> buildAlloys(List<MeltingRecipes.Won> melts, List<CastingRecipe> casting, List<AlloyRecipe> alloys) {
        Map<Fluid, List<CastingRecipe>> byFluid = byFluid(casting);
        Map<Fluid, List<CasterDisplay.Input>> ores = new IdentityHashMap<>();
        Map<Fluid, List<CasterDisplay.Input>> refined = new IdentityHashMap<>();
        for (CasterDisplay.Input group : groups(melts)) {
            if (group.melting().byproduct().isEmpty()) {
                (group.scalesWithCore() ? ores : refined)
                        .computeIfAbsent(group.melting().fluid(), fluid -> new ArrayList<>()).add(group);
            }
        }
        // Dirty dust and crushed ore scale too, but where the metal has a real ore the page is about that one.
        ores.replaceAll((fluid, groups) -> {
            List<CasterDisplay.Input> mined = groups.stream().filter(group -> group.melting().ore()).toList();
            return mined.isEmpty() ? groups : mined;
        });
        refined.replaceAll((fluid, groups) -> {
            List<CasterDisplay.Input> plain = groups.stream().filter(group -> group.items().stream().anyMatch(CasterRows::isPlain))
                    .map(group -> new CasterDisplay.Input(group.items().stream()
                            .filter(CasterDisplay::isRefined).toList(), group.melting())).toList();
            return plain.isEmpty() ? groups : plain;
        });
        List<CasterDisplay> displays = new ArrayList<>();
        for (AlloyRecipe alloy : alloys) {
            List<CastingRecipe> casts = byFluid.getOrDefault(alloy.result().getFluid(), List.of());
            if (casts.isEmpty() || !CasterRecipes.isOffered(alloy, fluid -> refined.containsKey(fluid) || ores.containsKey(fluid))) {
                continue;
            }
            List<Fluid> fluids = alloy.inputs().stream().map(FluidStack::getFluid).toList();
            boolean hasOre = fluids.stream().anyMatch(ores::containsKey);
            for (CastingRecipe cast : casts) {
                smallest(alloy, cast, fluids.stream().map(refined::get).toList()).ifPresent(displays::add);
                if (hasOre) {
                    smallest(alloy, cast, fluids.stream().map(fluid -> ores.getOrDefault(fluid, refined.get(fluid))).toList())
                            .ifPresent(displays::add);
                }
            }
        }
        return displays;
    }

    static boolean isPlain(ItemStack item) {
        return PLAIN_FORMS.stream().anyMatch(form -> is(item, form));
    }

    static boolean is(ItemStack item, String form) {
        return item.getTags().map(TagKey::location)
                .anyMatch(tag -> (tag.getNamespace().equals("c") || tag.getNamespace().equals(Forgeweave.MODID))
                        && tag.getPath().startsWith(form));
    }

    /** The page with the fewest casts, and among those the fewest items, that one group from each of {@code choices} makes. */
    private static Optional<CasterDisplay> smallest(AlloyRecipe alloy, CastingRecipe cast, List<List<CasterDisplay.Input>> choices) {
        List<List<CasterDisplay.Input>> picks = List.of(List.of());
        for (List<CasterDisplay.Input> choice : choices) {
            if (choice == null) {
                return Optional.empty(); // a metal that only comes as ore
            }
            picks = picks.stream().flatMap(pick -> choice.stream()
                    .map(group -> Stream.concat(pick.stream(), Stream.of(group)).toList())).toList();
        }
        return picks.stream().map(pick -> new CasterDisplay(pick, alloy, cast)).filter(CasterRows::fitsTheInput)
                .min(Comparator.<CasterDisplay>comparingInt(page -> page.counts(SmelteryCore.STANDARD).outputs().getFirst().getCount())
                        .thenComparingInt(page -> page.counts(SmelteryCore.STANDARD).inputCounts().stream().mapToInt(count -> count).sum()));
    }

    /** Whether an order for one page goes in and comes out whole, under any core. */
    private static boolean fitsTheInput(CasterDisplay display) {
        return Arrays.stream(SmelteryCore.values()).map(display::counts)
                .allMatch(counts -> counts.inputCounts().stream().mapToInt(count -> -Math.floorDiv(-count, 64) * 64).sum() <= MOST_ITEMS
                        && counts.outputs().stream().allMatch(output -> output.getCount() <= MOST_ITEMS));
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
        if (!useful.isEmpty() && fitsTheInput(display)) {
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
                        && Arrays.stream(one.cast().get().getItems()).anyMatch(other.cast().get()));
    }

    private CasterRows() {}
}
