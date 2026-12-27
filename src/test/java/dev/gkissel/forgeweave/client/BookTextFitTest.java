package dev.gkissel.forgeweave.client;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import javax.imageio.ImageIO;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import net.minecraft.SharedConstants;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.RegistryOps;
import net.minecraft.server.Bootstrap;

import dev.gkissel.forgeweave.client.book.BookGeometry;
import dev.gkissel.forgeweave.client.book.BookLayout;
import dev.gkissel.forgeweave.client.book.MaterialPageContent;
import dev.gkissel.forgeweave.material.Material;

/**
 * Playtest 1.0.0 line 98: the cover subtitle ran off the cover and the index labels ran into each
 * other. {@code BookPaginationTest} already keeps text from running off the bottom of a leaf; this
 * is the sideways half.
 *
 * <p>Widths come from vanilla's own {@code ascii.png}, measured the way {@code BitmapProvider}
 * does it (the rightmost opaque column, plus one pixel of spacing) with the space provider's 4px
 * advance, so no client is needed and a wider translation fails here too.
 */
class BookTextFitTest {

    private static final int GLYPH = 8;
    private static final int SPACE_ADVANCE = 4;
    private static final int[] ADVANCE = new int[128];
    static JsonObject lang;

    @BeforeAll
    static void loadGlyphsAndLang() throws IOException {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        // Through a Minecraft class: the test runs as the forgeweave module, which cannot see another
        // module's resources by its own class.
        try (InputStream in = Bootstrap.class.getResourceAsStream("/assets/minecraft/textures/font/ascii.png")) {
            assertNotNull(in, "vanilla ascii.png is not on the test classpath");
            BufferedImage sheet = ImageIO.read(in);
            for (int c = 0; c < ADVANCE.length; c++) {
                int width = 0;
                for (int col = GLYPH - 1; col >= 0 && width == 0; col--) {
                    for (int row = 0; row < GLYPH; row++) {
                        int argb = sheet.getRGB((c % 16) * GLYPH + col, (c / 16) * GLYPH + row);
                        if ((argb >>> 24) != 0) {
                            width = col + 1;
                            break;
                        }
                    }
                }
                ADVANCE[c] = width + 1;
            }
        }
        ADVANCE[' '] = SPACE_ADVANCE;
        lang = JsonParser.parseString(Files.readString(projectRoot()
                .resolve("src/generated/resources/assets/forgeweave/lang/en_us.json"), StandardCharsets.UTF_8))
                .getAsJsonObject();
    }

    private static Path projectRoot() {
        Path dir = Path.of("").toAbsolutePath();
        for (Path candidate = dir; candidate != null; candidate = candidate.getParent()) {
            if (Files.exists(candidate.resolve("settings.gradle"))) {
                return candidate;
            }
        }
        throw new AssertionError("could not locate project root (no settings.gradle found above " + dir + ")");
    }

    static int width(String text) {
        int width = 0;
        for (char c : text.toCharArray()) {
            assertTrue(c < ADVANCE.length, "no ascii glyph for '" + c + "' in " + text);
            width += ADVANCE[c];
        }
        return width;
    }

    @Test
    void theGlyphTableMatchesVanillasKnownAdvances() {
        assertTrue(ADVANCE['a'] == 6 && ADVANCE['i'] == 2 && ADVANCE['l'] == 3 && ADVANCE['t'] == 4,
                "ascii.png was not measured the way vanilla's Font does");
    }

    @Test
    void theCoverSubtitleStaysOnTheCoverAndLeftOfTheNextArrow() {
        String subtitle = lang.get("book.forgeweave.subtitle").getAsString();
        int textWidth = width(subtitle);
        float scale = BookLayout.fitScale(textWidth, BookLayout.COVER_SUBTITLE_W, BookLayout.COVER_SUBTITLE_SCALE);

        // BookScreen#renderCover centres the subtitle 7 scaled pixels right of the screen centre.
        float centre = 7 * scale;
        float left = centre - textWidth * scale / 2;
        float right = centre + textWidth * scale / 2;
        int screenWidth = 427;
        int arrowLeft = BookGeometry.nextArrowX(screenWidth, true) - screenWidth / 2;

        assertTrue(left >= -BookGeometry.PAGE_WIDTH_UNSCALED / 2F,
                "\"" + subtitle + "\" starts " + left + "px from the centre, past the cover's left edge");
        assertTrue(right <= arrowLeft,
                "\"" + subtitle + "\" ends " + right + "px from the centre, under the next arrow at " + arrowLeft);
    }

    /** A trait line is one unwrapped line, so its name has to fit, in every block of every material's page. */
    @Test
    void everyMaterialPagesTraitLinesFitTheLeaf() throws IOException {
        RegistryOps<JsonElement> ops = RegistryOps.create(JsonOps.INSTANCE,
                RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY));
        int armorBlocks = 0;
        try (Stream<Path> files = Files.list(projectRoot().resolve("src/main/resources/data/forgeweave/forgeweave/material"))) {
            for (Path file : files.sorted().toList()) {
                Material material = Material.CODEC.parse(ops, JsonParser.parseString(Files.readString(file))).getOrThrow();
                for (MaterialPageContent.StatGroup group : MaterialPageContent.statGroups(material)) {
                    // The heading sits right of a half-size icon.
                    assertFits(file, 10, lang.get(group.nameKey()).getAsString());
                    for (MaterialPageContent.TraitLine trait : group.traits()) {
                        assertFits(file, 0, text(trait.line()));
                    }
                    assertPlatingTableFits(file, group);
                    armorBlocks += group.nameKey().equals(MaterialPageContent.ARMOR_TRAITS) ? 1 : 0;
                }
            }
        }
        assertTrue(armorBlocks > 100, "non-vacuity: only " + armorBlocks + " materials show armor traits");
    }

    private static void assertFits(Path file, int x, String line) {
        assertTrue(x + width(line) <= BookLayout.PAGE_TEXT_W,
                file.getFileName() + ": \"" + line + "\" runs past the leaf's " + BookLayout.PAGE_TEXT_W + "px");
    }

    /** The plating table's columns share what its widest label leaves, and no number may reach the next one. */
    private static void assertPlatingTableFits(Path file, MaterialPageContent.StatGroup group) {
        if (group.plating().isEmpty()) {
            return;
        }
        int labels = 10 + width(lang.get(group.nameKey()).getAsString());
        for (int row = 0; row < MaterialPageContent.PLATING_ROWS; row++) {
            String key = ((TranslatableContents) group.plating().getFirst().label(row).getContents()).getKey();
            labels = Math.max(labels, width(lang.get(key).getAsString().replace("%s", "")));
        }
        int pitch = (BookLayout.PAGE_TEXT_W - labels - 4) / group.plating().size();
        for (MaterialPageContent.PlatingPiece piece : group.plating()) {
            for (int row = 0; row < MaterialPageContent.PLATING_ROWS; row++) {
                String number = piece.value(row).getString();
                assertTrue(width(number) < pitch, file.getFileName() + ": \"" + number + "\" fills its " + pitch + "px column");
            }
        }
    }

    /** A component in the mod's own English, which the test's language table does not hold. */
    private static String text(Component line) {
        String own = line.getContents() instanceof TranslatableContents text ? english(text.getKey()) : line.getString();
        return own + line.getSiblings().stream().map(BookTextFitTest::text).collect(Collectors.joining());
    }

    /** A trait defined in the datapack has no name of its own until the server loads it, so its file gives the family. */
    private static String english(String key) {
        if (lang.has(key)) {
            return lang.get(key).getAsString();
        }
        if (!key.startsWith("trait.")) {
            return Component.translatable(key).getString();
        }
        try {
            JsonObject definition = JsonParser.parseString(Files.readString(projectRoot().resolve(
                    "src/main/resources/data/forgeweave/forgeweave/trait_definition/" + key.split("\\.")[2] + ".json"))).getAsJsonObject();
            return lang.get("trait.forgeweave." + definition.get("family").getAsString() + ".name").getAsString()
                    + " " + Component.translatable("enchantment.level." + definition.get("level").getAsInt()).getString();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Test
    void everyIndexLabelFitsItsColumn() {
        Map<String, Integer> labels = new TreeMap<>();
        lang.entrySet().stream()
                .filter(entry -> entry.getKey().matches("book\\.forgeweave\\.section\\.[a-z_]+"))
                .forEach(entry -> labels.put(entry.getValue().getAsString(), width(entry.getValue().getAsString())));
        assertFalse(labels.isEmpty(), "non-vacuity: no book.forgeweave.section.* labels in en_us.json");

        for (Map.Entry<String, Integer> label : labels.entrySet()) {
            float drawn = label.getValue() * BookLayout.fitScale(label.getValue(), BookLayout.INDEX_COLUMN_W, 1.0F);
            assertTrue(drawn <= BookLayout.INDEX_COLUMN_W,
                    "\"" + label.getKey() + "\" draws " + drawn + "px wide in a " + BookLayout.INDEX_COLUMN_W
                            + "px index column");
        }
    }
}
