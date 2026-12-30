package dev.gkissel.forgeweave.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import javax.imageio.ImageIO;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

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
 * <p>Widths come from vanilla's own glyph sheets, measured the way {@code BitmapProvider} does it (the
 * rightmost opaque column, plus one pixel of spacing) with the space provider's 4px advance, so no
 * client is needed. Every shipped language is measured, since Portuguese runs longer than English.
 */
class BookTextFitTest {

    private static final int SPACE_ADVANCE = 4;
    /** What Unifont gives a Chinese character: 16px at half scale, plus one of spacing. */
    private static final int WIDE_ADVANCE = 9;
    /** From here on the vanilla sheets have no glyphs of their own, and Unifont draws every one full width. */
    private static final int FIRST_WIDE = 0x2E80;
    private static final Map<Integer, Integer> ADVANCE = new HashMap<>();
    static JsonObject lang;

    @BeforeAll
    static void loadGlyphs() throws IOException {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        ADVANCE.put((int) ' ', SPACE_ADVANCE);
        for (JsonElement entry : JsonParser.parseString(new String(vanilla("font/include/default.json"),
                StandardCharsets.UTF_8)).getAsJsonObject().getAsJsonArray("providers")) {
            JsonObject provider = entry.getAsJsonObject();
            if (provider.get("type").getAsString().equals("bitmap")) {
                measure(provider);
            }
        }
    }

    private static byte[] vanilla(String asset) throws IOException {
        // Through a Minecraft class: the test runs as the forgeweave module, which cannot see another
        // module's resources by its own class.
        try (InputStream in = Bootstrap.class.getResourceAsStream("/assets/minecraft/" + asset)) {
            assertNotNull(in, "vanilla " + asset + " is not on the test classpath");
            return in.readAllBytes();
        }
    }

    /** One sheet of glyphs. The first sheet that has a character is the one the game draws it from. */
    private static void measure(JsonObject provider) throws IOException {
        BufferedImage sheet = ImageIO.read(new ByteArrayInputStream(
                vanilla("textures/" + provider.get("file").getAsString().replace("minecraft:", ""))));
        JsonArray rows = provider.getAsJsonArray("chars");
        int cellW = sheet.getWidth() / (int) rows.get(0).getAsString().codePoints().count();
        int cellH = sheet.getHeight() / rows.size();
        float scale = (provider.has("height") ? provider.get("height").getAsInt() : 8) / (float) cellH;
        for (int row = 0; row < rows.size(); row++) {
            int[] chars = rows.get(row).getAsString().codePoints().toArray();
            for (int i = 0; i < chars.length; i++) {
                if (chars[i] != 0) {
                    int inked = inked(sheet, i * cellW, row * cellH, cellW, cellH);
                    ADVANCE.putIfAbsent(chars[i], (int) (0.5 + inked * scale) + 1);
                }
            }
        }
    }

    /** The rightmost column with ink in it, counted from 1. */
    private static int inked(BufferedImage sheet, int x, int y, int width, int height) {
        for (int col = width - 1; col >= 0; col--) {
            for (int row = 0; row < height; row++) {
                if ((sheet.getRGB(x + col, y + row) >>> 24) != 0) {
                    return col + 1;
                }
            }
        }
        return 0;
    }

    /** Every language the mod ships, for a {@code @MethodSource}. */
    static Stream<String> languages() {
        return Stream.of("en_us", "pt_br", "zh_cn");
    }

    static void load(String language) throws IOException {
        lang = JsonParser.parseString(Files.readString(projectRoot().resolve(language.equals("en_us")
                ? "src/generated/resources/assets/forgeweave/lang/en_us.json"
                : "src/main/resources/assets/forgeweave/lang/" + language + ".json"), StandardCharsets.UTF_8))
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
        for (int c : text.codePoints().toArray()) {
            Integer advance = c >= FIRST_WIDE ? Integer.valueOf(WIDE_ADVANCE) : ADVANCE.get(c);
            assertNotNull(advance, "no vanilla glyph for '" + Character.toString(c) + "' in " + text);
            width += advance;
        }
        return width;
    }

    @Test
    void theGlyphTableMatchesVanillasKnownAdvances() {
        assertEquals(List.of(6, 2, 3, 4, 6), "ailtç".chars().mapToObj(ADVANCE::get).toList(),
                "the sheets were not measured the way vanilla's Font does");
    }

    @ParameterizedTest
    @MethodSource("languages")
    void theCoverSubtitleStaysOnTheCoverAndLeftOfTheNextArrow(String language) throws IOException {
        load(language);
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
    @ParameterizedTest
    @MethodSource("languages")
    void everyMaterialPagesTraitLinesFitTheLeaf(String language) throws IOException {
        load(language);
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

    /** A component in the loaded language's own words, which the test's language table does not hold. */
    private static String text(Component line) {
        String own = line.getContents() instanceof TranslatableContents text ? words(text.getKey()) : line.getString();
        return own + line.getSiblings().stream().map(BookTextFitTest::text).collect(Collectors.joining());
    }

    /** A trait defined in the datapack has no name of its own until the server loads it, so its file gives the family. */
    private static String words(String key) {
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

    @ParameterizedTest
    @MethodSource("languages")
    void everyIndexLabelFitsItsColumn(String language) throws IOException {
        load(language);
        Map<String, Integer> labels = new TreeMap<>();
        lang.entrySet().stream()
                .filter(entry -> entry.getKey().matches("book\\.forgeweave\\.section\\.[a-z_]+"))
                .forEach(entry -> labels.put(entry.getValue().getAsString(), width(entry.getValue().getAsString())));
        assertFalse(labels.isEmpty(), "non-vacuity: no book.forgeweave.section.* labels in " + language);

        for (Map.Entry<String, Integer> label : labels.entrySet()) {
            float drawn = label.getValue() * BookLayout.fitScale(label.getValue(), BookLayout.INDEX_COLUMN_W, 1.0F);
            assertTrue(drawn <= BookLayout.INDEX_COLUMN_W,
                    "\"" + label.getKey() + "\" draws " + drawn + "px wide in a " + BookLayout.INDEX_COLUMN_W
                            + "px index column");
        }
    }

    /** The title of the Tool Station and the Tool Forge shares its row with the name field. */
    @ParameterizedTest
    @MethodSource("languages")
    void everyStationTitleEndsBeforeTheNameField(String language) throws IOException {
        load(language);
        int room = ToolStationScreen.NAME_FIELD_X - 2 - 8; // the field's frame, and vanilla's titleLabelX
        for (String key : List.of("gui.forgeweave.tool_station.title", "gui.forgeweave.tool_forge.title")) {
            String title = lang.get(key).getAsString();
            assertTrue(width(title) <= room, "\"" + title + "\" is " + width(title) + " wide, the row has " + room);
        }
    }
}
