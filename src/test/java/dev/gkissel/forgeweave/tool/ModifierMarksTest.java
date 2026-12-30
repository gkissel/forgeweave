package dev.gkissel.forgeweave.tool;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Stream;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import net.minecraft.SharedConstants;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.ItemStack;

import dev.gkissel.forgeweave.item.ArmorPieceItem;
import dev.gkissel.forgeweave.menu.ToolAssemblyRecipes;
import dev.gkissel.forgeweave.modifier.Fortification;
import dev.gkissel.forgeweave.modifier.ForgeweaveModifiers;
import dev.gkissel.forgeweave.modifier.ModifierApplication;
import dev.gkissel.forgeweave.modifier.ModifierReplacement;

/**
 * Every modifier shows on every item it goes on. This walks what the Tool Station accepts, so a new
 * modifier or a new tool fails here until it has art ({@code scripts/generate_modifier_marks.py}) or
 * a line in {@link #EXEMPT}. {@link ModifierArtTest} covers the overlays that come from 1.12.
 */
class ModifierMarksTest {

    /**
     * Registered modifiers that draw nothing on purpose. The per-material embossments draw nothing
     * either: 1.12 gives them no art, and they are generated, so {@code ids()} does not list them.
     */
    private static final Set<String> EXEMPT = Set.of();

    /** Their enchantments only go on maces and tridents, which {@code acceptsToolShape} cannot tell without a world. */
    private static final ResourceLocation WIND_BURST = id("wind_burst");
    private static final ResourceLocation LOYALTY = id("loyalty");
    private static final ResourceLocation KNOWLEDGE = id("knowledge_of_the_ages");

    @BeforeAll
    static void bootstrapMinecraft() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath("forgeweave", path);
    }

    private static Path textures() {
        for (Path candidate = Path.of("").toAbsolutePath(); candidate != null; candidate = candidate.getParent()) {
            if (Files.exists(candidate.resolve("settings.gradle"))) {
                return candidate.resolve("src/main/resources/assets/forgeweave/textures");
            }
        }
        throw new AssertionError("could not locate project root");
    }

    private static BufferedImage read(String texture) {
        Path png = textures().resolve(texture + ".png");
        try {
            return ImageIO.read(png.toFile());
        } catch (IOException exception) {
            throw new UncheckedIOException(png.toString(), exception);
        }
    }

    /** The painted pixels of a texture, as {@code y * width + x}. */
    private static Set<Integer> pixels(String texture) {
        BufferedImage image = read(texture);
        Set<Integer> painted = new HashSet<>();
        for (int y = 0; y < image.getHeight(); y++) {
            for (int x = 0; x < image.getWidth(); x++) {
                if (image.getRGB(x, y) >>> 24 != 0) {
                    painted.add(y * image.getWidth() + x);
                }
            }
        }
        return painted;
    }

    private static List<ResourceLocation> accepted(ToolAssemblyRecipes.Entry entry) {
        ItemStack stack = new ItemStack(entry.tool().get());
        return ForgeweaveModifiers.ids().stream()
                .filter(modifier -> ModifierApplication.acceptsToolShape(null, ForgeweaveModifiers.get(modifier), stack))
                .filter(modifier -> !modifier.equals(WIND_BURST) || entry.constants() == ToolConstants.WARMACE)
                .filter(modifier -> !modifier.equals(LOYALTY) || entry.constants() == ToolConstants.TRIDENT)
                .filter(modifier -> !EXEMPT.contains(modifier.getPath()))
                .sorted().toList();
    }

    @Test
    void everyModifierAnItemTakesHasArtOnIt() {
        List<String> missing = new ArrayList<>();
        for (ToolAssemblyRecipes.Entry entry : ToolAssemblyRecipes.ENTRIES) {
            String tool = entry.constants().id();
            for (ResourceLocation modifier : accepted(entry)) {
                for (int level = 1; level <= ModifierArt.levelSprites(modifier); level++) {
                    String icon = ModifierArt.overlay(tool, modifier, 0, level);
                    if (icon == null || !Files.isRegularFile(textures().resolve(icon + ".png"))) {
                        missing.add(tool + " x " + modifier + " level " + level + " -> " + icon);
                    }
                    if (entry.tool().get() instanceof ArmorPieceItem) {
                        String worn = ModifierArt.wornMark(tool, modifier, level);
                        if (worn == null || !Files.isRegularFile(textures().resolve(worn + ".png"))) {
                            missing.add("worn " + tool + " x " + modifier + " level " + level + " -> " + worn);
                        }
                    }
                }
            }
        }
        assertTrue(missing.isEmpty(), "modifiers with no art (scripts/generate_modifier_marks.py):\n"
                + String.join("\n", missing));
    }

    /** A file no accepted pair draws is dead weight, and usually a misspelled name. */
    @Test
    void everyMarkFileIsDrawnBySomeItem() throws IOException {
        Set<String> drawn = new HashSet<>();
        for (ToolAssemblyRecipes.Entry entry : ToolAssemblyRecipes.ENTRIES) {
            for (ResourceLocation modifier : accepted(entry)) {
                for (int level = 1; level <= ModifierArt.levelSprites(modifier); level++) {
                    drawn.add(ModifierArt.overlay(entry.constants().id(), modifier, 0, level));
                    drawn.add(ModifierArt.wornMark(entry.constants().id(), modifier, level));
                }
            }
        }
        Set<String> orphans = new TreeSet<>();
        for (String directory : List.of("tools/mods/", "models/armor/mods/")) {
            try (Stream<Path> files = Files.list(textures().resolve(directory))) {
                files.map(file -> directory + file.getFileName().toString().replace(".png", ""))
                        .filter(texture -> !drawn.contains(texture))
                        .forEach(orphans::add);
            }
        }
        // Fortification ids are generated per material, so ids() has none of them.
        assertEquals(Set.of("tools/mods/mattock_fortification"), orphans);
    }

    /**
     * Two marks on one item never share a pixel, on the icon or on the worn piece. A modifier and the one
     * that replaces it may, since no piece has both.
     */
    @Test
    void marksNeverShareAPixel() {
        List<String> clashes = new ArrayList<>();
        for (ToolAssemblyRecipes.Entry entry : ToolAssemblyRecipes.ENTRIES) {
            String tool = entry.constants().id();
            List<ResourceLocation> marks = new ArrayList<>(accepted(entry));
            if (entry.constants() == ToolConstants.MATTOCK) {
                marks.add(Fortification.idFor(id("cobalt")));
            }
            marks.removeIf(modifier -> !ModifierArt.hasMark(tool, modifier));
            Map<Integer, List<ResourceLocation>> icon = new HashMap<>();
            Map<Integer, List<ResourceLocation>> worn = new HashMap<>();
            for (ResourceLocation modifier : marks) {
                claim(icon, ModifierArt.overlay(tool, modifier), modifier, clashes);
                String sheet = ModifierArt.wornMark(tool, modifier, 1);
                if (sheet != null) {
                    claim(worn, sheet, modifier, clashes);
                }
            }
        }
        assertTrue(clashes.isEmpty(), "marks on top of each other:\n" + String.join("\n", clashes));
    }

    private static void claim(Map<Integer, List<ResourceLocation>> taken, String texture, ResourceLocation modifier,
            List<String> clashes) {
        Set<Integer> pixels = pixels(texture);
        assertFalse(pixels.isEmpty(), texture + " is empty");
        for (int pixel : pixels) {
            List<ResourceLocation> owners = taken.computeIfAbsent(pixel, unused -> new ArrayList<>());
            for (ResourceLocation other : owners) {
                if (!ModifierReplacement.replaces(modifier, other) && !ModifierReplacement.replaces(other, modifier)) {
                    clashes.add(texture + " and " + other + " at " + pixel);
                }
            }
            owners.add(modifier);
        }
    }

    /** A mark lies over the 1.12 overlays; it must leave at least a third of each one in sight. */
    @Test
    void noMarkHidesAnUpstreamOverlay() {
        List<String> hidden = new ArrayList<>();
        for (ToolAssemblyRecipes.Entry entry : ToolAssemblyRecipes.ENTRIES) {
            String tool = entry.constants().id();
            for (ResourceLocation modifier : accepted(entry)) {
                if (ModifierArt.hasMark(tool, modifier)) {
                    continue;
                }
                Set<Integer> overlay = pixels(ModifierArt.overlay(tool, modifier));
                for (ResourceLocation mark : accepted(entry)) {
                    if (ModifierArt.hasMark(tool, mark)) {
                        Set<Integer> left = new HashSet<>(overlay);
                        left.removeAll(pixels(ModifierArt.overlay(tool, mark)));
                        if (left.size() * 3 < overlay.size()) {
                            hidden.add(tool + ": " + mark + " leaves " + left.size() + "/" + overlay.size() + " of " + modifier);
                        }
                    }
                }
            }
        }
        assertTrue(hidden.isEmpty(), String.join("\n", hidden));
    }

    /** Knowledge of the Ages is yellow, then halfway to green, then green, in the same pixels. */
    @Test
    void knowledgeOfTheAgesChangesColorWithItsLevel() {
        assertEquals("tools/mods/pickaxe_knowledge_of_the_ages", ModifierArt.overlay("pickaxe", KNOWLEDGE, 0, 1));
        assertEquals("tools/mods/pickaxe_knowledge_of_the_ages_2", ModifierArt.overlay("pickaxe", KNOWLEDGE, 0, 2));
        assertEquals("tools/mods/pickaxe_knowledge_of_the_ages_3", ModifierArt.overlay("pickaxe", KNOWLEDGE, 0, 3));
        assertEquals("tools/mods/pickaxe_knowledge_of_the_ages_3", ModifierArt.overlay("pickaxe", KNOWLEDGE, 0, 9),
                "a level past the last sprite keeps the last one");
        assertEquals("tools/mods/pickaxe_searing", ModifierArt.overlay("pickaxe", id("searing"), 0, 3));
        for (ToolAssemblyRecipes.Entry entry : ToolAssemblyRecipes.ENTRIES) {
            if (!accepted(entry).contains(KNOWLEDGE)) {
                continue;
            }
            String first = ModifierArt.overlay(entry.constants().id(), KNOWLEDGE, 0, 1);
            for (int level = 2; level <= 3; level++) {
                assertEquals(pixels(first), pixels(first + "_" + level), first);
            }
            int at = pixels(first).iterator().next();
            int[] colors = Stream.of("", "_2", "_3").mapToInt(level -> read(first + level).getRGB(at % 16, at / 16)).toArray();
            assertNotEquals(colors[0], colors[1]);
            assertNotEquals(colors[1], colors[2]);
            for (int shift = 0; shift <= 16; shift += 8) {
                int low = colors[0] >> shift & 0xFF;
                int high = colors[2] >> shift & 0xFF;
                assertEquals((low + high) / 2, colors[1] >> shift & 0xFF, "level 2 is halfway, " + first);
            }
        }
    }

    /** Art that the item could never have must not be promised either. */
    @Test
    void itemsThatRefuseAModifierDrawNothingForIt() {
        assertNull(ModifierArt.overlay("pickaxe", id("melee_protection")));
        assertNull(ModifierArt.overlay("vein_hammer", id("harvest_width")));
        assertNull(ModifierArt.overlay("broadsword", WIND_BURST));
        assertNull(ModifierArt.overlay("shield", KNOWLEDGE));
        assertNull(ModifierArt.overlay("heavy_boots", id("goggles")));
        assertNull(ModifierArt.overlay("broadsword", ResourceLocation.fromNamespaceAndPath("other", "searing")));
        assertNull(ModifierArt.wornMark("pickaxe", id("searing"), 1));
        assertNull(ModifierArt.wornMark("shield", id("diamond"), 1));
    }
}
