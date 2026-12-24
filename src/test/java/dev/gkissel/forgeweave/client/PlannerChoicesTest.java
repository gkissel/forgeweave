package dev.gkissel.forgeweave.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import net.minecraft.SharedConstants;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.ItemStack;

import dev.gkissel.forgeweave.material.ShippedMaterials;
import dev.gkissel.forgeweave.menu.ToolAssemblyRecipes;
import dev.gkissel.forgeweave.planner.Blueprint;
import dev.gkissel.forgeweave.tool.ToolConstants;
import dev.gkissel.forgeweave.trait.TraitFamilies;

/** Issue #1349: the planner's material picker names the traits the built item gets, and no others. */
class PlannerChoicesTest {

    private static HolderLookup.Provider registries;

    @BeforeAll
    static void loadShippedMaterials() throws IOException {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        registries = ShippedMaterials.registries();
    }

    @Test
    void everyChoiceInEverySlotShowsOnlyTraitsTheBuiltItemHas() {
        int checked = 0;
        for (ToolAssemblyRecipes.Entry entry : ToolAssemblyRecipes.ENTRIES) {
            Blueprint plan = plan(entry);
            for (int slot = 0; slot < entry.slotCount(); slot++) {
                for (PlannerChoices.Choice choice : choices(entry, plan, slot, "")) {
                    Set<String> built = traitsOf(plan.with(slot, choice.id()));
                    Set<String> shown = names(choice.traits());
                    assertTrue(built.containsAll(shown), entry.constants().id() + " slot " + slot + " " + choice.id()
                            + " shows " + shown + ", the build has " + built);
                    checked++;
                }
            }
        }
        assertTrue(checked > 1000, "non-vacuity: only " + checked + " choices checked");
    }

    /** The other direction: with one material in every slot it fits, no trait of the build goes unmentioned. */
    @Test
    void theSlotsTogetherShowEveryTraitTheBuiltItemHas() {
        for (ToolAssemblyRecipes.Entry entry : ToolAssemblyRecipes.ENTRIES) {
            for (ResourceLocation material : Blueprint.materialsFor(registries, entry, 0)) {
                Blueprint plan = plan(entry);
                for (int slot = 0; slot < entry.slotCount(); slot++) {
                    if (Blueprint.fitsSlot(registries, entry, slot, material)) {
                        plan = plan.with(slot, material);
                    }
                }
                Set<String> shown = new LinkedHashSet<>();
                for (int slot = 0; slot < entry.slotCount(); slot++) {
                    ResourceLocation picked = plan.materials().get(slot);
                    choices(entry, plan, slot, "").stream().filter(choice -> choice.id().equals(picked))
                            .forEach(choice -> shown.addAll(names(choice.traits())));
                }
                assertEquals(traitsOf(plan), shown, entry.constants().id() + " in " + material);
            }
        }
    }

    @Test
    void amethystBronzeInAHeavyLargePlateShowsItsArmorTrait() {
        String crystalstrike = name("crystalstrike");
        String crumbling = name("crumbling");
        for (ToolConstants.Entry piece : ToolConstants.HEAVY_ARMOR) {
            ToolAssemblyRecipes.Entry entry = ToolAssemblyRecipes.ENTRIES.stream()
                    .filter(row -> row.constants() == piece).findFirst().orElseThrow();
            Blueprint plan = plan(entry);
            assertEquals(Set.of(crystalstrike), names(amethystBronze(entry, plan, 2, "")), piece.id());
            assertFalse(choices(entry, plan, 2, crumbling).stream().anyMatch(PlannerChoicesTest::isAmethystBronze),
                    piece.id() + ": searching for Crumbling must not find it");
            assertEquals(Set.of(crystalstrike), names(amethystBronze(entry, plan, 2, crystalstrike)), piece.id());
        }
        ToolAssemblyRecipes.Entry hammer = ToolAssemblyRecipes.ENTRIES.stream()
                .filter(row -> row.constants() == ToolConstants.HAMMER).findFirst().orElseThrow();
        assertEquals(Set.of(crumbling), names(amethystBronze(hammer, plan(hammer), 2, "")), "the same part in a hammer");
    }

    private static List<Component> amethystBronze(ToolAssemblyRecipes.Entry entry, Blueprint plan, int slot, String filter) {
        return choices(entry, plan, slot, filter).stream().filter(PlannerChoicesTest::isAmethystBronze)
                .findFirst().orElseThrow().traits();
    }

    private static boolean isAmethystBronze(PlannerChoices.Choice choice) {
        return choice.id().getPath().equals("amethyst_bronze");
    }

    private static List<PlannerChoices.Choice> choices(ToolAssemblyRecipes.Entry entry, Blueprint plan, int slot, String filter) {
        return PlannerChoices.list(registries, entry, plan, slot, PlannerChoices.Sort.NAME, filter);
    }

    /** The first material that fits each slot. */
    private static Blueprint plan(ToolAssemblyRecipes.Entry entry) {
        List<ResourceLocation> materials = new ArrayList<>();
        for (int slot = 0; slot < entry.slotCount(); slot++) {
            materials.add(Blueprint.materialsFor(registries, entry, slot).get(0));
        }
        return new Blueprint(BuiltInRegistries.ITEM.getKey(entry.tool().get()), materials);
    }

    private static Set<String> traitsOf(Blueprint plan) {
        ItemStack built = plan.preview(registries).orElseThrow();
        return names(StationText.traits(null, StationText.traitIdsOf(built)));
    }

    private static Set<String> names(List<Component> traits) {
        Set<String> names = new LinkedHashSet<>();
        traits.forEach(trait -> names.add(trait.getString()));
        return names;
    }

    private static String name(String trait) {
        return TraitFamilies.name(ResourceLocation.fromNamespaceAndPath("forgeweave", trait)).getString();
    }
}
