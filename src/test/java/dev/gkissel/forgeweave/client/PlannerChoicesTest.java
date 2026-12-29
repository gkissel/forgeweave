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
import net.minecraft.network.chat.contents.TranslatableContents;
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
        registries = ShippedMaterials.registries("flint");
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

    /** Issue #1481: an armor choice says what its part gives, and which of its traits add nothing there. */
    @Test
    void anArmorChoiceSaysWhatThePartGivesAndWhichTraitsAddNothing() {
        ToolAssemblyRecipes.Entry entry = entryOf(ToolConstants.HEAVY_CHESTPLATE);
        ResourceLocation cobalt = material("cobalt");
        Blueprint plan = plan(entry).with(0, cobalt).with(1, material("iron")).with(2, cobalt);

        assertEquals(List.of("gui.forgeweave.armor_part.plating", "gui.forgeweave.stat.durability",
                        "gui.forgeweave.stat.armor", "gui.forgeweave.stat.toughness",
                        "gui.forgeweave.stat.knockback_resistance", "gui.forgeweave.planner.trait_on_another_part"),
                notes(entry, plan, 0, cobalt), "cobalt plating, with cobalt in the large plate too");
        assertEquals(List.of("gui.forgeweave.armor_part.maille", "gui.forgeweave.stat.toughness",
                        "gui.forgeweave.stat.knockback_resistance", "gui.forgeweave.armor_part.worse"),
                notes(entry, plan, 1, material("iron")), "iron is worse than the cobalt plating");
        assertEquals(List.of("gui.forgeweave.armor_part.maille", "gui.forgeweave.stat.toughness",
                        "gui.forgeweave.stat.knockback_resistance"),
                notes(entry, plan, 1, material("netherite")), "netherite is better");
        assertEquals(List.of("gui.forgeweave.armor_part.large_plate", "gui.forgeweave.stat.extra_armor",
                        "gui.forgeweave.armor_part.worse", "gui.forgeweave.trait.idle_on_armor"),
                notes(entry, plan, 2, material("flint")), "flint has one trait there, and it is for tools");

        ToolAssemblyRecipes.Entry hammer = entryOf(ToolConstants.HAMMER);
        assertEquals(List.of(), notes(hammer, plan(hammer), 2, material("stone")), "a tool part needs no note");
    }

    /** The station and the planner's stat panel say the same for the finished piece. */
    @Test
    void anArmorPieceListsItsPartsAndTheTraitsThatCountOnce() {
        ToolAssemblyRecipes.Entry entry = entryOf(ToolConstants.HEAVY_CHESTPLATE);
        ItemStack piece = plan(entry).with(0, material("cobalt")).with(1, material("iron")).with(2, material("cobalt"))
                .preview(registries).orElseThrow();
        assertEquals(List.of("gui.forgeweave.armor_part.row", "gui.forgeweave.armor_part.plating",
                        "gui.forgeweave.armor_part.row", "gui.forgeweave.armor_part.maille", "gui.forgeweave.armor_part.worse",
                        "gui.forgeweave.armor_part.row", "gui.forgeweave.armor_part.large_plate"),
                keys(StationText.armorParts(registries, piece)));
        assertEquals(List.of("gui.forgeweave.trait.repeated"), keys(StationText.armorTraitNotes(registries, piece)));

        ItemStack mixed = plan(entry).with(0, material("cobalt")).with(1, material("iron")).with(2, material("flint"))
                .preview(registries).orElseThrow();
        assertEquals(List.of("gui.forgeweave.trait.idle_on_armor"), keys(StationText.armorTraitNotes(registries, mixed)));

        ItemStack hammer = plan(entryOf(ToolConstants.HAMMER)).preview(registries).orElseThrow();
        assertTrue(StationText.armorParts(registries, hammer).isEmpty() && StationText.armorTraitNotes(registries, hammer).isEmpty());
    }

    private static ToolAssemblyRecipes.Entry entryOf(ToolConstants.Entry constants) {
        return ToolAssemblyRecipes.ENTRIES.stream().filter(row -> row.constants() == constants).findFirst().orElseThrow();
    }

    private static ResourceLocation material(String path) {
        return ResourceLocation.fromNamespaceAndPath("forgeweave", path);
    }

    private static List<String> notes(ToolAssemblyRecipes.Entry entry, Blueprint plan, int slot, ResourceLocation material) {
        return keys(choices(entry, plan, slot, "").stream().filter(choice -> choice.id().equals(material))
                .findFirst().orElseThrow().notes());
    }

    private static List<String> keys(List<Component> lines) {
        return lines.stream().map(line -> ((TranslatableContents) line.getContents()).getKey()).toList();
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
