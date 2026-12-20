package dev.gkissel.forgeweave.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import javax.imageio.ImageIO;

import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.Direction;

import dev.gkissel.forgeweave.client.model.ForgeweaveQuads;
import dev.gkissel.forgeweave.tool.ToolArt;

/**
 * The glaive's and the halberd's longer shaft in hand (issue #1261): the handle layer drawn a second
 * time further down the sprite's diagonal, with the art drawn so that the repeat has no seam.
 */
class HeldShaftTest {

    private static BakedQuad quad(int tintIndex) {
        Vector3f centre = new Vector3f(0.5f, 0.5f, 0.5f);
        return new BakedQuad(centre, centre, centre, centre, 0L, 0L, 0L, 0L, Direction.NORTH,
                new BakedQuad.MaterialInfo(null, null, null, null, null, tintIndex, null, 0, true));
    }

    private static float position(BakedQuad quad, int axis) {
        return quad.position0().get(axis);
    }

    @Test
    void onlyTheHandleLayerIsRepeatedDownTheDiagonal() {
        List<BakedQuad> held = ForgeweaveQuads.withLongShaft(List.of(quad(0), quad(1), quad(2)), 8);

        assertEquals(4, held.size(), "three layers plus one copy of the handle");
        BakedQuad copy = held.get(3);
        assertEquals(0, copy.materialInfo().tintIndex(), "the copy must take the handle material's finish and tint");
        assertEquals(0.0f, position(copy, 0), 1.0E-5f, "8 pixels to the left");
        assertEquals(0.0f, position(copy, 1), 1.0E-5f, "8 pixels down");
        assertEquals(0.5f, position(copy, 2), 1.0E-5f, "still in the sprite's plane");
        assertEquals(0.5f, position(held.get(0), 0), 1.0E-5f, "the original must stay where it was");
    }

    /** The repeat's first row lands on the butt cap, so it has to look like the next row of the shaft. */
    @Test
    void theShaftRepeatsWithoutASeam() throws IOException {
        for (String tool : List.of("glaive", "halberd")) {
            assertNoSeam(tool);
        }
    }

    private static void assertNoSeam(String tool) throws IOException {
        BufferedImage handle = ImageIO.read(projectRoot()
                .resolve("src/main/resources/assets/forgeweave/textures/tools/" + tool + "_handle.png").toFile());
        int pixels = ToolArt.heldShaftPixels(tool);
        assertEquals(8, pixels, tool + " must be held on the longer shaft");
        int top = 15 - pixels;
        for (int x = 0; x < 3; x++) {
            int core = pixels - 1 + x;
            assertEquals(Integer.toHexString(handle.getRGB(core - 2, top + 2)), Integer.toHexString(handle.getRGB(core, top)),
                    tool + " row " + top + " must look like the shaft row 2 below it, or the repeat shows a seam");
        }
    }

    private static Path projectRoot() {
        for (Path dir = Path.of("").toAbsolutePath(); dir != null; dir = dir.getParent()) {
            if (Files.exists(dir.resolve("settings.gradle"))) {
                return dir;
            }
        }
        throw new AssertionError("could not locate the project root");
    }
}
