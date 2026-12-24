package dev.gkissel.forgeweave.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import com.mojang.blaze3d.platform.NativeImage;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import net.minecraft.SharedConstants;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.ItemStack;

import dev.gkissel.forgeweave.item.ArmorPieceItem;
import dev.gkissel.forgeweave.item.ForgeweaveDataComponents;
import dev.gkissel.forgeweave.item.ForgeweaveItems;
import dev.gkissel.forgeweave.modifier.ModifierEntry;

/** The marks pass of worn armor: which sheets a stack draws, and how they become one texture. */
class WornModifierMarksTest {

    @BeforeAll
    static void bootstrapMinecraft() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static ModifierEntry modifier(String path, int level) {
        return new ModifierEntry(ResourceLocation.fromNamespaceAndPath("forgeweave", path), level);
    }

    private static ItemStack heavyHelmet(ModifierEntry... modifiers) {
        ItemStack stack = new ItemStack(ForgeweaveItems.ARMOR_HEAVY_HELMET.get());
        stack.set(ForgeweaveDataComponents.MODIFIERS.get(), List.of(modifiers));
        return stack;
    }

    @Test
    void aPieceDrawsTheMarksOfItsModifiers() {
        assertEquals(List.of("models/armor/mods/heavy_helmet_diamond", "models/armor/mods/heavy_helmet_knowledge_of_the_ages_2"),
                WornModifierMarks.of(heavyHelmet(modifier("diamond", 1), modifier("knowledge_of_the_ages", 2),
                        modifier("not_a_modifier", 1))));
    }

    /** No marks means no pass at all: the tint hook answers 0 for an empty list. */
    @Test
    void aPieceWithoutMarksDrawsNothingMore() {
        assertTrue(WornModifierMarks.of(new ItemStack(ForgeweaveItems.ARMOR_BOOTS.get())).isEmpty());
        assertTrue(WornModifierMarks.of(ItemStack.EMPTY).isEmpty());
        ItemStack bare = new ItemStack(ForgeweaveItems.ARMOR_HELMET.get());
        assertNull(bare.getItem().getArmorTexture(bare, null, null, ArmorPieceItem.MARKS_LAYER, false));
    }

    /** Hiding modifier visuals on the item hides them on the body too. */
    @Test
    void hiddenVisualsStayHiddenWhenWorn() {
        ItemStack stack = heavyHelmet(modifier("diamond", 1));
        stack.set(ForgeweaveDataComponents.HIDE_MODIFIER_VISUALS.get(), true);
        assertTrue(WornModifierMarks.of(stack).isEmpty());
    }

    /** A mod that draws every layer regardless gets an empty sheet, not a missing texture. */
    @Test
    void theLayersOwnSheetsAreEmpty() throws IOException {
        for (boolean inner : new boolean[] {false, true}) {
            Path png = projectRoot().resolve("src/main/resources/assets/forgeweave/"
                    + ArmorPieceItem.MARKS_LAYER.texture(inner).getPath());
            try (InputStream stream = Files.newInputStream(png); NativeImage image = NativeImage.read(stream)) {
                assertEquals(64, image.getWidth());
                assertEquals(32, image.getHeight());
                for (int pixel : image.getPixelsRGBA()) {
                    assertEquals(0, pixel >>> 24);
                }
            }
        }
    }

    @Test
    void sheetsOfDifferentSizesComposeIntoOne() {
        NativeImage small = new NativeImage(64, 32, true);
        small.setPixelRGBA(3, 5, 0xFF112233);
        NativeImage large = new NativeImage(128, 64, true);
        large.setPixelRGBA(20, 21, 0xFF445566);
        try (NativeImage sheet = WornModifierMarks.compose(List.of(small, large))) {
            assertEquals(128, sheet.getWidth());
            assertEquals(64, sheet.getHeight());
            assertEquals(0xFF112233, sheet.getPixelRGBA(6, 10));
            assertEquals(0xFF112233, sheet.getPixelRGBA(7, 11));
            assertEquals(0xFF445566, sheet.getPixelRGBA(20, 21));
            assertEquals(0, sheet.getPixelRGBA(21, 21));
        }
    }

    private static Path projectRoot() {
        for (Path candidate = Path.of("").toAbsolutePath(); candidate != null; candidate = candidate.getParent()) {
            if (Files.exists(candidate.resolve("settings.gradle"))) {
                return candidate;
            }
        }
        throw new AssertionError("could not locate project root");
    }
}
