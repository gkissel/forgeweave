package dev.gkissel.forgeweave.jei;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.IntStream;

import net.minecraft.core.HolderLookup;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.api.modifier.Modifier;
import dev.gkissel.forgeweave.client.book.ModifyPageContent;
import dev.gkissel.forgeweave.item.PartItem;
import dev.gkissel.forgeweave.menu.ToolAssemblyRecipes;
import dev.gkissel.forgeweave.modifier.ForgeweaveModifiers;
import dev.gkissel.forgeweave.modifier.Fortification;
import dev.gkissel.forgeweave.modifier.ModifierApplication;
import dev.gkissel.forgeweave.modifier.ModifierLevelCost;

/**
 * The tools on a modifier page: each one a viewer cycles through, before and after the level the page
 * is about. The second list is the first with the modifier on, by position, so the two slots always show
 * the same tool and the difference is what the modifier does to its looks and its tooltip.
 *
 * <p>The tools are made of iron, because its plain grey lets every modifier's mark show. Building one is
 * the slow part, so each is built once per session and copied from there.
 *
 * @param before the tools without the modifier
 * @param after the same tools with it, at the first level the page buys
 */
public record ModifierPreview(List<ItemStack> before, List<ItemStack> after) {
    private static final ResourceLocation MATERIAL = ResourceLocation.fromNamespaceAndPath(Forgeweave.MODID, "iron");

    /** The tools built so far, for one session only: they hold on to its registries. */
    private record Session(HolderLookup.Provider registries, Map<ToolAssemblyRecipes.Entry, ItemStack> built) {}

    private static volatile Session session = new Session(null, Map.of());

    /** @param registries the session's registries, or {@code null} before a world is joined */
    public static ModifierPreview of(ModifierLevelCost cost, HolderLookup.Provider registries) {
        if (registries != null && cost.recipe().modifier().equals(Fortification.RECIPE_ID)) {
            return fortified(cost, registries);
        }
        Modifier modifier = ForgeweaveModifiers.get(cost.recipe().modifier());
        if (registries == null || modifier == null) {
            // A refill, a gem or an id nothing here knows: no level to put on, so nothing to compare.
            List<ItemStack> tools = ModifierApplicationRecipes.tools(cost.recipe(), registries);
            return new ModifierPreview(tools, tools);
        }
        List<ItemStack> before = ModifyPageContent.compatibleEntries(registries, modifier).stream()
                .map(entry -> built(registries, entry)).toList();
        return new ModifierPreview(before, before.stream()
                .map(tool -> ModifierApplication.withModifier(registries, tool, cost.recipe(), cost.unitsReached())).toList());
    }

    /** Whether the tools go with the kits in the first slot, one of each, as Fortification's do. */
    public boolean followsFirstSlot(ModifierLevelCost cost) {
        return cost.recipe().modifier().equals(Fortification.RECIPE_ID)
                && !cost.slots().isEmpty() && cost.slots().getFirst().size() == before.size();
    }

    /** The kit decides what Fortification does, so there is a tool for every kit the page cycles through. */
    private static ModifierPreview fortified(ModifierLevelCost cost, HolderLookup.Provider registries) {
        List<ItemStack> tools = ModifierApplicationRecipes.ANY_TOOL.stream()
                .map(tool -> ToolAssemblyRecipes.entryFor(tool).map(entry -> built(registries, entry)).orElse(tool)).toList();
        List<ItemStack> before = new ArrayList<>();
        List<ItemStack> after = new ArrayList<>();
        for (int way = 0; way < cost.ways(); way++) {
            ItemStack tool = tools.get(way % tools.size());
            Optional<Fortification.Outcome> outcome = Fortification.resolve(registries, tool, cost.way(way));
            before.add(tool);
            after.add(outcome.map(Fortification.Outcome::output).filter(output -> !output.isEmpty()).orElse(tool));
        }
        return new ModifierPreview(List.copyOf(before), List.copyOf(after));
    }

    private static ItemStack built(HolderLookup.Provider registries, ToolAssemblyRecipes.Entry entry) {
        Session current = session;
        if (current.registries() != registries) {
            current = new Session(registries, new ConcurrentHashMap<>());
            session = current;
        }
        return current.built().computeIfAbsent(entry, tool -> {
            List<PartItem.Kind> kinds = IntStream.range(0, tool.slotCount()).mapToObj(i -> tool.part(i).kind()).toList();
            // Iron has no bowstring, fletching or shaft stats. Those slots take what the guide book uses.
            return ToolAssemblyRecipes.assemble(registries, tool, kinds.stream()
                            .map(kind -> ironMakes(kind) ? MATERIAL : ModifyPageContent.demoMaterial(kind, 0)).toList())
                    .or(() -> ToolAssemblyRecipes.assemble(registries, tool, IntStream.range(0, kinds.size())
                            .mapToObj(i -> ModifyPageContent.demoMaterial(kinds.get(i), i)).toList()))
                    .orElseGet(() -> new ItemStack(tool.tool().get()));
        });
    }

    private static boolean ironMakes(PartItem.Kind kind) {
        return kind != PartItem.Kind.BOWSTRING && kind != PartItem.Kind.FLETCHING && kind != PartItem.Kind.SHAFT;
    }
}
