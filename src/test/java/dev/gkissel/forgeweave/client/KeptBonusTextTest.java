package dev.gkissel.forgeweave.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.io.IOException;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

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

import dev.gkissel.forgeweave.item.ForgeweaveDataComponents;
import dev.gkissel.forgeweave.material.ShippedMaterials;
import dev.gkissel.forgeweave.menu.ToolAssemblyRecipes;
import dev.gkissel.forgeweave.tool.ArmorStats;
import dev.gkissel.forgeweave.tool.ToolConstants;
import dev.gkissel.forgeweave.tool.ToolMaterials;

/** Issue #1481: the screens show the bonus an old armor piece keeps, and warn before a part swap drops it. */
class KeptBonusTextTest {

    private static final String KEPT = "gui.forgeweave.armor_part.kept";
    private static HolderLookup.Provider registries;

    @BeforeAll
    static void loadShippedMaterials() throws IOException {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        registries = ShippedMaterials.registries();
    }

    private static ItemStack piece(String... materials) {
        ToolAssemblyRecipes.Entry entry = ToolAssemblyRecipes.ENTRIES.stream()
                .filter(row -> row.constants() == ToolConstants.HEAVY_CHESTPLATE).findFirst().orElseThrow();
        return ToolAssemblyRecipes.assemble(registries, entry, Arrays.stream(materials)
                .map(name -> ResourceLocation.fromNamespaceAndPath("forgeweave", name)).toList()).orElseThrow();
    }

    /** Netherite, copper and copper as version 1.3.0 saved it. */
    private static ItemStack old() {
        ItemStack piece = piece("netherite", "copper", "copper");
        piece.set(ForgeweaveDataComponents.ARMOR_STATS.get(), new ArmorStats(8.0F * 1.4F, 3.0F, 0.1F, 592));
        return piece;
    }

    private static List<String> keys(List<Component> lines) {
        return lines.stream().map(line -> ((TranslatableContents) line.getContents()).getKey()).toList();
    }

    /** The key and numbers of every value in a "+0.4 armor, +0.75 toughness" list. */
    private static List<String> values(Component line) {
        Component list = (Component) ((TranslatableContents) line.getContents()).getArgs()[0];
        return Stream.concat(Stream.of(list), list.getSiblings().stream()).map(Component::getContents)
                .filter(TranslatableContents.class::isInstance).map(TranslatableContents.class::cast)
                .map(value -> value.getKey().substring(KEPT.length() + 1) + " " + value.getArgs()[0]).toList();
    }

    @Test
    void theStatsShowTheKeptBonusOnAPieceThatHasOne() {
        ItemStack piece = old();
        ToolAssemblyRecipes.refreshStats(registries, piece);
        Component line = StationText.armorStats(piece).getLast();
        assertEquals(List.of(KEPT), keys(List.of(line)));
        // Knockback resistance x10, like the stat above it.
        assertEquals(List.of("armor 0.4", "toughness 0.75", "knockback_resistance 0.25"), values(line));

        assertFalse(keys(StationText.armorStats(piece("netherite", "copper", "copper"))).contains(KEPT),
                "a new piece keeps nothing");
    }

    @Test
    void aSwapWarnsWithWhatItWouldDrop() {
        ItemStack ticked = old();
        ToolAssemblyRecipes.refreshStats(registries, ticked);
        ItemStack swapped = piece("netherite", "iron", "copper");
        for (ItemStack before : List.of(ticked, old())) {
            Component warning = StationText.swapWarning(registries, before, swapped).orElseThrow();
            assertEquals(List.of(KEPT + ".swap"), keys(List.of(warning)));
            assertEquals(List.of("armor 0.4", "toughness 0.75", "knockback_resistance 0.25"), values(warning));
        }
    }

    @Test
    void nothingElseWarns() {
        ItemStack repaired = old();
        repaired.set(DataComponents.DAMAGE, 0);
        assertEquals(Optional.empty(), StationText.swapWarning(registries, old(), repaired), "a repair keeps the bonus");
        assertEquals(Optional.empty(), StationText.swapWarning(registries, piece("netherite", "copper", "copper"),
                piece("netherite", "iron", "copper")), "a new piece has nothing to lose");
        assertEquals(Optional.empty(), StationText.swapWarning(registries, ItemStack.EMPTY,
                piece("netherite", "iron", "copper")), "an assembly has no piece before it");
    }

    /** Vine makes no plating, which is what a datapack that takes the plating stats away leaves behind. */
    @Test
    void anOldPieceWhosePlatingLostItsStatsKeepsNothing() {
        ItemStack before = old();
        before.set(ForgeweaveDataComponents.TOOL_MATERIALS.get(), ToolMaterials.of(ToolConstants.HEAVY_CHESTPLATE.parts(),
                Stream.of("vine", "copper", "copper")
                        .map(name -> ResourceLocation.fromNamespaceAndPath("forgeweave", name)).toList()));
        assertEquals(ArmorStats.Kept.NOTHING, ToolAssemblyRecipes.keptBonus(registries, before));
        assertEquals(Optional.empty(), StationText.swapWarning(registries, before, piece("netherite", "iron", "copper")));
    }
}
