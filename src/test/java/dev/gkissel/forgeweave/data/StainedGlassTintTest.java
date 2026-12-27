package dev.gkissel.forgeweave.data;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import org.junit.jupiter.api.Test;

/**
 * Guards issue #951, both halves of it.
 *
 * <p>The tint half: all 16 clear stained glass colors rendered as the bare greyscale sprite. The
 * block and item color handlers {@code ForgeweaveGlassColors} registers only ever run for a face
 * that declares a {@code tintindex}, and the generated models sat on vanilla's
 * {@code minecraft:block/cube_all}, whose faces declare none. So the handlers were registered,
 * correct, and never consulted. The fix is the parent every 1.12 connected-texture block model used
 * upstream: Mantle's {@code block/tinted_cube}, ported here as {@code models/block/tinted_cube.json}
 * (NOTICE.md), a plain full cube plus {@code tintindex: 0} on all six faces.
 *
 * <p>The connected-texture half: both glasses shipped only upstream's {@code normal} frame, the
 * isolated tile, on every face, so a wall of glass showed a border grid instead of one joined pane.
 * All eleven frames now ship per glass, bound by the nine models Mantle's {@code connected_*} files
 * define, one blockstate variant per combination of six neighbour flags.
 *
 * <p>Plain filesystem scan of the shipped and generated JSON, the same approach
 * {@link ChestModelTest} and {@link TextureReferenceAuditTest} take: a revert fails here rather than
 * at a playtest.
 */
class StainedGlassTintTest {

    private static final List<String> FACES = List.of("down", "up", "north", "south", "west", "east");

    /** Every dye color's block id, in {@code DyeColor} declaration order. */
    private static final List<String> COLORS = List.of(
            "white", "orange", "magenta", "light_blue", "yellow", "lime", "pink", "gray",
            "light_gray", "cyan", "purple", "blue", "brown", "green", "red", "black");

    /** Mantle's nine connected models, by the suffix their file names carry after {@code connected_}. */
    private static final List<String> MODEL_SUFFIXES = List.of(
            "0", "1", "2", "2_angle", "3_t1", "3_t2", "3_angle", "4_angle", "4_cross");

    /** Upstream's eleven connected-texture frames per glass. */
    private static final List<String> FRAMES = List.of(
            "normal", "u", "r", "ud", "ul", "ur", "lr", "udr", "udl", "ulr", "udlr");

    /**
     * Each glass's texture set and whether upstream draws it on the translucent layer (the stained
     * glass) or the cutout one (the clear glass). 26.x models carry no {@code render_type}: the
     * chunk layer comes from the sprite's alpha, which lands a glass with holes on cutout by itself,
     * and a face that must blend says {@code force_translucent} on its texture instead.
     */
    private static final Map<String, Boolean> GLASS_SETS = Map.of(
            "clear_glass", false,
            "clear_stained_glass", true);

    private static Path projectRoot() {
        Path dir = Path.of("").toAbsolutePath();
        for (Path candidate = dir; candidate != null; candidate = candidate.getParent()) {
            if (Files.exists(candidate.resolve("settings.gradle"))) {
                return candidate;
            }
        }
        throw new AssertionError("could not locate project root (no settings.gradle found above " + dir + ")");
    }

    private static JsonObject readJson(Path path) throws IOException {
        assertTrue(Files.isRegularFile(path), "expected model JSON at " + path);
        return JsonParser.parseString(Files.readString(path, StandardCharsets.UTF_8)).getAsJsonObject();
    }

    /** A 26.x model texture: a bare sprite id, or {@code {"sprite": ..., "force_translucent": ...}}. */
    private static String sprite(JsonElement texture) {
        return texture.isJsonObject() ? texture.getAsJsonObject().get("sprite").getAsString() : texture.getAsString();
    }

    private static boolean forcesTranslucent(JsonElement texture) {
        return texture.isJsonObject() && texture.getAsJsonObject().has("force_translucent")
                && texture.getAsJsonObject().get("force_translucent").getAsBoolean();
    }

    @Test
    void theSharedParentPutsATintIndexOnEveryFace() throws IOException {
        JsonObject model = readJson(projectRoot()
                .resolve("src/main/resources/assets/forgeweave/models/block/tinted_cube.json"));
        JsonObject faces = model.getAsJsonArray("elements").get(0).getAsJsonObject().getAsJsonObject("faces");

        for (String face : FACES) {
            assertTrue(faces.has(face), "block/tinted_cube is missing its " + face + " face");
            JsonObject definition = faces.getAsJsonObject(face);
            assertTrue(definition.has("tintindex"),
                    "block/tinted_cube's " + face + " face carries no tintindex, so no color handler can "
                            + "reach it (issue #951)");
            assertEquals(0, definition.get("tintindex").getAsInt(),
                    "block/tinted_cube's " + face + " face must use tint index 0, the index "
                            + "ForgeweaveGlassColors answers");
            assertEquals("#" + face, definition.get("texture").getAsString(),
                    "block/tinted_cube's " + face + " face must leave its texture unbound, one key per face, "
                            + "so a connected-texture model can bind a different frame to each");
        }
    }

    @Test
    void bothGlassesShipAllElevenFramesOnNineTintedModels() throws IOException {
        Path root = projectRoot();
        Path sprites = root.resolve("src/main/resources/assets/forgeweave/textures/derived/block/connected");
        Path models = root.resolve("src/generated/resources/assets/forgeweave/models/block/connected");

        for (Map.Entry<String, Boolean> glass : GLASS_SETS.entrySet()) {
            String set = glass.getKey();
            for (String frame : FRAMES) {
                assertTrue(Files.isRegularFile(sprites.resolve(set).resolve(frame + ".png")),
                        set + " is missing upstream's \"" + frame + "\" connected-texture frame; a glass "
                                + "drawn from \"normal\" alone shows a border grid, not a joined pane");
            }

            for (String suffix : MODEL_SUFFIXES) {
                JsonObject model = readJson(models.resolve(set).resolve(suffix + ".json"));
                assertNotEquals("minecraft:block/cube_all", model.get("parent").getAsString(),
                        set + "/" + suffix + " is back on vanilla's untinted cube (issue #951)");
                assertEquals("forgeweave:block/tinted_cube", model.get("parent").getAsString(),
                        set + "/" + suffix + " must inherit the tinted cube parent");
                JsonObject textures = model.getAsJsonObject("textures");
                for (String face : FACES) {
                    assertEquals(glass.getValue(), forcesTranslucent(textures.get(face)),
                            set + "/" + suffix + "'s " + face + " face must keep upstream's render layer ("
                                    + (glass.getValue() ? "translucent" : "cutout") + ")");
                    String texture = sprite(textures.get(face));
                    assertTrue(texture.startsWith("forgeweave:derived/block/connected/" + set + "/"),
                            set + "/" + suffix + "'s " + face + " face must bind one of that glass's own "
                                    + "connected frames, got " + texture);
                }
            }

            // The isolated frame on all six faces is what an item in a hand or a slot shows, and it is
            // what upstream's own blockstate gives its "inventory" variant.
            JsonObject isolated = readJson(models.resolve(set).resolve("0.json")).getAsJsonObject("textures");
            for (String face : FACES) {
                assertEquals("forgeweave:derived/block/connected/" + set + "/normal",
                        sprite(isolated.get(face)),
                        set + "/0 is the no-neighbours model; every face must be the isolated frame");
            }
        }
    }

    @Test
    void everyStainedColorDrawsFromTheSharedConnectedModelSet() throws IOException {
        Path root = projectRoot();
        Path blockstates = root.resolve("src/generated/resources/assets/forgeweave/blockstates");
        Path items = root.resolve("src/generated/resources/assets/forgeweave/models/item");

        for (String color : COLORS) {
            String name = color + "_stained_clear_glass";
            JsonObject variants = readJson(blockstates.resolve(name + ".json")).getAsJsonObject("variants");

            // Six boolean neighbour flags, so 64 combinations, and upstream's own blockstate lists a
            // model for every one of them.
            assertEquals(64, variants.size(),
                    name + " must map all 64 combinations of its six connected_* flags");
            for (Map.Entry<String, JsonElement> variant : variants.entrySet()) {
                String model = variant.getValue().getAsJsonObject().get("model").getAsString();
                assertTrue(model.startsWith("forgeweave:block/connected/clear_stained_glass/"),
                        name + " variant \"" + variant.getKey() + "\" points at " + model
                                + " rather than the shared connected model set");
            }

            // Item models inherit a connected model, so the tint index reaches the inventory sprite and
            // the hand render by the same route the block does.
            assertEquals("forgeweave:block/connected/clear_stained_glass/0",
                    readJson(items.resolve(name + ".json")).get("parent").getAsString(),
                    name + "'s item model must be the isolated frame");
            // 26.x: an item's tint index is answered by its client item's "tints" list, not by a
            // registered item colour handler, so that list is where the colour has to be.
            JsonObject clientItem = readJson(root.resolve("src/generated/resources/assets/forgeweave/items/" + name + ".json"))
                    .getAsJsonObject("model");
            assertEquals("forgeweave:item/" + name, clientItem.get("model").getAsString(),
                    name + "'s client item must draw its item model");
            assertTrue(clientItem.has("tints") && clientItem.getAsJsonArray("tints").size() == 1,
                    name + "'s client item must tint index 0, or the inventory sprite is the bare greyscale (issue #951)");
        }
    }

    /** Issue #1282: one state and one sprite on every face, so a copycat has no border to show. */
    @Test
    void borderlessGlassHasOneStateOnATintedTranslucentModel() throws IOException {
        Path generated = projectRoot().resolve("src/generated/resources/assets/forgeweave");
        for (String family : List.of("borderless_clear", "glinting_borderless_clear")) {
            String clear = family + "_glass";
            assertOneBlockModel(generated, clear, clear);
            // The uncolored icon has a sprite of its own, strong enough to see in a slot.
            assertOneSpriteCube(generated.resolve("models/item/" + clear + ".json"), "forgeweave:item/" + clear);

            String stained = family + "_stained_glass";
            for (String color : COLORS) {
                String block = color + "_stained_" + clear;
                assertOneBlockModel(generated, block, stained);
                assertEquals("forgeweave:block/" + stained,
                        readJson(generated.resolve("models/item/" + block + ".json")).get("parent").getAsString(),
                        block + "'s item model");
            }
        }
    }

    /** Issue #1494: every pane draws from the full block's own eleven frames, on that block's render layer. */
    @Test
    void panesDrawFromTheFullBlocksFrames() throws IOException {
        Path generated = projectRoot().resolve("src/generated/resources/assets/forgeweave");
        for (Map.Entry<String, Boolean> glass : GLASS_SETS.entrySet()) {
            String set = glass.getKey();
            JsonObject textures = readJson(generated.resolve("models/block/" + set + "_pane.json")).getAsJsonObject("textures");
            for (String frame : FRAMES) {
                assertEquals("forgeweave:derived/block/connected/" + set + "/" + frame, sprite(textures.get(frame)));
                assertEquals(glass.getValue(), forcesTranslucent(textures.get(frame)), set + "/" + frame);
            }
        }
        for (String color : COLORS) {
            assertPane(generated, color + "_stained_clear_glass_pane", "clear_stained_glass");
        }
        assertPane(generated, "clear_glass_pane", "clear_glass");
    }

    private static void assertPane(Path generated, String block, String set) throws IOException {
        JsonObject variant = readJson(generated.resolve("blockstates/" + block + ".json"))
                .getAsJsonObject("variants").getAsJsonObject("");
        assertEquals("forgeweave:connected_pane", variant.get("type").getAsString());
        assertEquals("forgeweave:block/" + set + "_pane", variant.get("model").getAsString());
        JsonObject item = readJson(generated.resolve("models/item/" + block + ".json"));
        assertEquals("minecraft:item/generated", item.get("parent").getAsString(), block + "'s icon is flat");
        assertEquals("forgeweave:derived/block/connected/" + set + "/normal",
                sprite(item.getAsJsonObject("textures").get("layer0")));
        JsonObject clientItem = readJson(generated.resolve("items/" + block + ".json")).getAsJsonObject("model");
        assertEquals(set.contains("stained"), clientItem.has("tints"), block + "'s icon tint");
    }

    private static void assertOneBlockModel(Path generated, String block, String model) throws IOException {
        JsonObject variants = readJson(generated.resolve("blockstates/" + block + ".json")).getAsJsonObject("variants");
        assertEquals(1, variants.size(), block + " must have no connection states");
        assertEquals("forgeweave:block/" + model,
                variants.getAsJsonObject("").get("model").getAsString(), block + "'s block model");
        assertOneSpriteCube(generated.resolve("models/block/" + model + ".json"), "forgeweave:block/" + model);
    }

    private static void assertOneSpriteCube(Path path, String texture) throws IOException {
        JsonObject model = readJson(path);
        assertEquals("forgeweave:block/tinted_cube", model.get("parent").getAsString(), path + "'s parent");
        for (String face : FACES) {
            JsonElement material = model.getAsJsonObject("textures").get(face);
            assertEquals(texture, sprite(material), path + "'s " + face);
            assertTrue(forcesTranslucent(material), path + "'s " + face + " must draw on the translucent layer");
        }
    }
}
