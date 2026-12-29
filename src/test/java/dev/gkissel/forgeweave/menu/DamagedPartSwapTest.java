package dev.gkissel.forgeweave.menu;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import net.minecraft.SharedConstants;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.Unbreakable;

import dev.gkissel.forgeweave.client.StationText;
import dev.gkissel.forgeweave.item.ForgeweaveDataComponents;
import dev.gkissel.forgeweave.item.ForgeweaveItems;
import dev.gkissel.forgeweave.material.Material;
import dev.gkissel.forgeweave.material.ShippedMaterials;
import dev.gkissel.forgeweave.menu.ToolAssemblyRecipes.Entry;
import dev.gkissel.forgeweave.menu.ToolAssemblyRecipes.Exchange;
import dev.gkissel.forgeweave.planner.Blueprint;
import dev.gkissel.forgeweave.tool.ToolConstants;

/** A damaged tool or armor piece uses up an old part that pays for its repairs, and gives every other part back. */
class DamagedPartSwapTest {

    private static HolderLookup.Provider registries;

    @BeforeAll
    static void loadShippedMaterials() throws IOException {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        registries = ShippedMaterials.registries();
    }

    private static Entry entry(ToolConstants.Entry constants) {
        return ToolAssemblyRecipes.ENTRIES.stream().filter(row -> row.constants() == constants).findFirst().orElseThrow();
    }

    /** Two materials that fit {@code slot}, the ones with the most common names first. */
    private static List<ResourceLocation> twoMaterials(Entry entry, int slot) {
        List<ResourceLocation> fitting = new ArrayList<>(registries.lookupOrThrow(Material.REGISTRY).listElementIds()
                .map(key -> key.location()).filter(id -> Blueprint.fitsSlot(registries, entry, slot, id)).sorted().toList());
        for (String preferred : List.of("string", "feather", "cobalt", "iron")) {
            ResourceLocation id = ResourceLocation.fromNamespaceAndPath("forgeweave", preferred);
            if (fitting.remove(id)) {
                fitting.addFirst(id);
            }
        }
        return fitting;
    }

    private static ItemStack built(Entry entry) {
        return ToolAssemblyRecipes.assemble(registries, entry, IntStream.range(0, entry.slotCount())
                .mapToObj(slot -> twoMaterials(entry, slot).getFirst()).toList()).orElseThrow();
    }

    /** The swap of slot {@code slot} alone, for the second material that fits it. */
    private static Exchange swap(Entry entry, ItemStack tool, int slot) {
        ItemStack part = new ItemStack(entry.part(slot));
        part.set(ForgeweaveDataComponents.MATERIAL.get(), twoMaterials(entry, slot).get(1));
        List<ItemStack> inputs = new ArrayList<>(Collections.nCopies(entry.slotCount(), ItemStack.EMPTY));
        inputs.set(slot, part);
        Exchange swap = ToolAssemblyRecipes.resolveExchange(registries, tool, inputs, true).orElseThrow();
        assertTrue(swap.rejection() == null && !swap.output().isEmpty(),
                entry.constants().id() + " slot " + slot + " must swap, got " + swap);
        return swap;
    }

    /** The slots of {@code tool} whose old part does not come back. */
    private static Set<Integer> usedUp(Entry entry, ItemStack tool) {
        return IntStream.range(0, entry.slotCount())
                .filter(slot -> twoMaterials(entry, slot).size() > 1)
                .filter(slot -> swap(entry, tool, slot).displacedParts().isEmpty())
                .boxed().collect(Collectors.toSet());
    }

    @Test
    void anUndamagedToolGivesEveryPartBack() {
        for (Entry entry : ToolAssemblyRecipes.ENTRIES) {
            assertEquals(Set.of(), usedUp(entry, built(entry)), entry.constants().id());
        }
    }

    @Test
    void aDamagedToolUsesUpEveryPartThatPaysForRepairsAndNoOther() {
        for (Entry entry : ToolAssemblyRecipes.ENTRIES) {
            ItemStack tool = built(entry);
            tool.set(DataComponents.DAMAGE, 1);
            Set<Integer> paying = entry.constants().repairSlots().stream()
                    .map(ToolConstants.RepairPart::slot).collect(Collectors.toSet());
            assertEquals(paying, usedUp(entry, tool), entry.constants().id());
        }
    }

    /** The same rule with the slots written out, for gear with one paying part, several, and heavy armor. */
    @Test
    void theSlotsAreTheHeadsAndThePlating() {
        Map<Entry, Set<Integer>> slots = Map.of(
                ToolAssemblyRecipes.entryFor(new ItemStack(ForgeweaveItems.TOOL_PICKAXE.get())).orElseThrow(), Set.of(0),
                entry(ToolConstants.HAMMER), Set.of(1, 2, 3),
                entry(ToolConstants.MATTOCK), Set.of(1, 2),
                entry(ToolConstants.HELMET), Set.of(0),
                entry(ToolConstants.HEAVY_CHESTPLATE), Set.of(0));
        slots.forEach((entry, expected) -> {
            ItemStack tool = built(entry);
            tool.set(DataComponents.DAMAGE, 1);
            assertEquals(expected, usedUp(entry, tool), entry.constants().id());
        });
    }

    @Test
    void aBrokenToolAndAnUnbreakableOneFollowTheSameRule() {
        Entry entry = entry(ToolConstants.HEAVY_CHESTPLATE);
        ItemStack broken = built(entry);
        broken.set(DataComponents.DAMAGE, 1);
        broken.set(ForgeweaveDataComponents.BROKEN.get(), true);
        ItemStack unbreakable = built(entry);
        unbreakable.set(DataComponents.DAMAGE, 1);
        unbreakable.set(DataComponents.UNBREAKABLE, new Unbreakable(true));
        for (ItemStack tool : List.of(broken, unbreakable)) {
            assertEquals(Set.of(0), usedUp(entry, tool));
        }
    }

    @Test
    void theStationNamesThePartThatIsUsedUp() {
        Entry entry = entry(ToolConstants.HEAVY_CHESTPLATE);
        ItemStack damaged = built(entry);
        damaged.set(DataComponents.DAMAGE, 1);

        List<Component> warnings = StationText.usedUpPartWarnings(damaged, swap(entry, damaged, 0).output());
        assertEquals(1, warnings.size());
        TranslatableContents warning = (TranslatableContents) warnings.getFirst().getContents();
        assertEquals("gui.forgeweave.exchange.used_up", warning.getKey());
        ItemStack oldPlating = new ItemStack(entry.part(0));
        oldPlating.set(ForgeweaveDataComponents.MATERIAL.get(), twoMaterials(entry, 0).getFirst());
        assertEquals(oldPlating.getHoverName(), warning.getArgs()[0]);
    }

    @Test
    void nothingElseWarns() {
        Entry entry = entry(ToolConstants.HEAVY_CHESTPLATE);
        ItemStack whole = built(entry);
        ItemStack damaged = whole.copy();
        damaged.set(DataComponents.DAMAGE, 1);

        assertEquals(List.of(), StationText.usedUpPartWarnings(whole, swap(entry, whole, 0).output()), "undamaged");
        assertEquals(List.of(), StationText.usedUpPartWarnings(damaged, swap(entry, damaged, 1).output()), "the maille");
        assertEquals(List.of(), StationText.usedUpPartWarnings(damaged, whole), "a repair");
        assertEquals(List.of(), StationText.usedUpPartWarnings(ItemStack.EMPTY, whole), "an assembly");
    }
}
