package dev.gkissel.forgeweave.data;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;

import javax.imageio.ImageIO;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import org.junit.jupiter.api.Test;

import dev.gkissel.forgeweave.tool.ToolArt;
import dev.gkissel.forgeweave.tool.ToolConstants;

/**
 * Issue #1261: the shield is the one tool whose model is solid geometry rather than a flat layer
 * stack, so it needs its own version of what {@link TextureReferenceAuditTest} checks for the others.
 * {@code scripts/generate_shield_art.py} writes the sprites and the geometry from the same grids;
 * these tests are what notices when one was edited without the other.
 */
class ShieldModelTest {

    private static final Path ROOT = projectRoot();
    private static final Path TEXTURES = ROOT.resolve("src/main/resources/assets/forgeweave/textures");
    private static final Path BASE_MODELS = ROOT.resolve("src/main/resources/assets/forgeweave/models/item");
    private static final Path MODELS = ROOT.resolve("src/generated/resources/assets/forgeweave/models/item");
    private static final List<String> LAYERS = ToolArt.layers(ToolConstants.SHIELD.parts());

    /** The grey ramp every tinted tool sprite uses, so the material colour lands the same way on all of them. */
    private static final Set<Integer> RAMP = Set.of(68, 160, 196, 219, 251);

    private static Path projectRoot() {
        Path dir = Path.of("").toAbsolutePath();
        for (Path candidate = dir; candidate != null; candidate = candidate.getParent()) {
            if (Files.exists(candidate.resolve("settings.gradle"))) {
                return candidate;
            }
        }
        throw new AssertionError("could not locate project root (no settings.gradle found above " + dir + ")");
    }

    private static JsonObject json(Path path) throws IOException {
        return JsonParser.parseString(Files.readString(path)).getAsJsonObject();
    }

    private static BufferedImage sprite(String path) throws IOException {
        return ImageIO.read(TEXTURES.resolve(path + ".png").toFile());
    }

    private static boolean opaque(BufferedImage image, int x, int y) {
        return image.getRGB(x, y) >>> 24 != 0;
    }

    @Test
    void everySpriteIsSixteenPixelsOfTheToolRamp() throws IOException {
        for (String path : List.of("tools/shield_handle", "tools/shield_head", "tools/shield_binding",
                "tools/shield_head_broken")) {
            BufferedImage image = sprite(path);
            assertEquals(16, image.getWidth(), path);
            assertEquals(16, image.getHeight(), path);
            for (int y = 0; y < 16; y++) {
                for (int x = 0; x < 16; x++) {
                    int argb = image.getRGB(x, y);
                    if (argb >>> 24 == 0) {
                        continue;
                    }
                    int red = argb >> 16 & 255;
                    assertEquals(255, argb >>> 24, path + " has soft alpha at " + x + "," + y);
                    assertTrue(red == (argb >> 8 & 255) && red == (argb & 255) && RAMP.contains(red),
                            path + " is off the grey ramp at " + x + "," + y);
                }
            }
        }
    }

    /**
     * Square on, which is how a slot draws it, the solid model has to be the flat sprite: every opaque
     * pixel is covered by a front face that samples that same pixel of the layer that owns it.
     */
    @Test
    void theModelSeenFromTheFrontIsTheSprite() throws IOException {
        JsonArray elements = json(BASE_MODELS.resolve("shield_base.json")).getAsJsonArray("elements");
        int[][] drawn = new int[16][16]; // tint index + 1 of the front-most face over each pixel
        float[][] depth = new float[16][16];
        for (JsonElement entry : elements) {
            JsonObject element = entry.getAsJsonObject();
            JsonObject front = element.getAsJsonObject("faces").getAsJsonObject("south");
            if (front == null) {
                continue;
            }
            JsonArray uv = front.getAsJsonArray("uv");
            float z = element.getAsJsonArray("to").get(2).getAsFloat();
            int x0 = element.getAsJsonArray("from").get(0).getAsInt();
            int x1 = element.getAsJsonArray("to").get(0).getAsInt();
            int y0 = 16 - element.getAsJsonArray("to").get(1).getAsInt();
            int y1 = 16 - element.getAsJsonArray("from").get(1).getAsInt();
            for (int y = y0; y < y1; y++) {
                for (int x = x0; x < x1; x++) {
                    if (z <= depth[y][x]) {
                        continue;
                    }
                    depth[y][x] = z;
                    drawn[y][x] = front.get("tintindex").getAsInt() + 1;
                    assertEquals(List.of(x0, y0, x1, y1), uv.asList().stream().map(JsonElement::getAsInt).toList(),
                            "front face over " + x + "," + y + " samples other pixels");
                }
            }
        }
        for (int layer = 0; layer < LAYERS.size(); layer++) {
            BufferedImage image = sprite(ToolArt.layer("shield", LAYERS.get(layer)));
            for (int y = 0; y < 16; y++) {
                for (int x = 0; x < 16; x++) {
                    assertEquals(opaque(image, x, y), drawn[y][x] == layer + 1,
                            LAYERS.get(layer) + " at " + x + "," + y + " differs between sprite and model");
                }
            }
        }
    }

    /** Broken is asked first, then whether the shield is raised, so a Broken one never shows the raised pose. */
    @Test
    void theShieldRaisesOnVanillasPropertyAndBrokenWins() throws IOException {
        List<ClientItemTree.Leaf> leaves = ClientItemTree.leaves(ROOT, "shield");
        assertEquals(3, leaves.size());
        assertEquals(Map.of("forgeweave:broken", true),
                ClientItemTree.leafFor(leaves, "forgeweave:item/shield_broken").conditions());
        assertEquals(Map.of("forgeweave:broken", false, "minecraft:using_item", true),
                ClientItemTree.leafFor(leaves, "forgeweave:item/shield_blocking").conditions());
        assertEquals(Map.of("forgeweave:broken", false, "minecraft:using_item", false),
                ClientItemTree.leafFor(leaves, "forgeweave:item/shield").conditions());

        JsonObject shield = json(MODELS.resolve("shield.json"));
        JsonObject raised = json(MODELS.resolve("shield_blocking.json"));
        assertEquals("forgeweave:item/shield_base", shield.get("parent").getAsString());
        assertEquals("forgeweave:item/shield_base_blocking", raised.get("parent").getAsString());
        assertEquals(shield.get("textures"), raised.get("textures"), "raising the shield must not repaint it");
    }

    /** The raised poses exist for both cameras and differ from the idle ones. */
    @Test
    void theRaisedPoseDiffersFromTheIdleOneInBothCameras() throws IOException {
        JsonObject idle = json(BASE_MODELS.resolve("shield_base.json")).getAsJsonObject("display");
        JsonObject raised = json(BASE_MODELS.resolve("shield_base_blocking.json")).getAsJsonObject("display");
        for (String context : List.of("thirdperson_righthand", "firstperson_righthand")) {
            assertTrue(idle.has(context) && raised.has(context), context);
            assertFalse(idle.get(context).equals(raised.get(context)), context);
        }
        // A left entry would replace vanilla's mirroring of the right one, which is what a symmetric shield wants.
        assertFalse(idle.has("thirdperson_lefthand") || raised.has("thirdperson_lefthand"));
        assertFalse(idle.has("firstperson_lefthand") || raised.has("firstperson_lefthand"));
    }
}
