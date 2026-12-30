package dev.gkissel.forgeweave.client.tierspread;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.Test;

/** {@link CoreMouths} finds the fire of a core by its lit and dark front, in the Forged and in the Legacy set. */
class CoreMouthsTest {
    private static final String BLOCKS = "assets/forgeweave/textures/derived/block/";
    private static final Path FORGED = root().resolve("src/main/resources/" + BLOCKS);
    private static final Path LEGACY = root().resolve("src/main/resources/resourcepacks/legacy/" + BLOCKS);

    private static Path root() {
        Path dir = Path.of("").toAbsolutePath();
        while (!Files.exists(dir.resolve("settings.gradle"))) {
            dir = dir.getParent();
        }
        return dir;
    }

    /** The fire of a front, row by row: a # burns. */
    private static List<String> fire(Path set, String lit, String dark) throws IOException {
        BufferedImage one = ImageIO.read(set.resolve(lit + ".png").toFile());
        BufferedImage other = ImageIO.read(set.resolve(dark + ".png").toFile());
        return java.util.stream.IntStream.range(0, 16).mapToObj(y -> {
            StringBuilder row = new StringBuilder();
            for (int x = 0; x < 16; x++) {
                row.append(CoreMouths.burns(one.getRGB(x, y), other.getRGB(x, y)) ? '#' : '.');
            }
            return row.toString();
        }).toList();
    }

    private static long count(List<String> fire) {
        return String.join("", fire).chars().filter(pixel -> pixel == '#').count();
    }

    @Test
    void theStandardCoresFireIsItsWholeOpeningInBothSets() throws IOException {
        for (Path set : List.of(FORGED, LEGACY)) {
            List<String> fire = fire(set, "standard_core_front_active", "standard_core_front_inactive");
            assertEquals(3, fire.stream().filter("....########...."::equals).count(), set.toString());
            assertEquals(24, count(fire), set.toString());
        }
    }

    @Test
    void theNetherCoresFireIsTheSameInOrangeAndInBlue() throws IOException {
        List<String> fire = fire(FORGED, "nether_core_front_active", "nether_core_front_inactive");
        assertEquals(20, count(fire));
        assertEquals(fire, fire(FORGED, "nether_core_v2_front_active", "nether_core_front_inactive"));
    }

    @Test
    void theStoneAroundTheDeepCoresCrackDoesNotGlow() throws IOException {
        List<String> fire = fire(FORGED, "deep_core_front_active", "deep_core_front_inactive");
        assertTrue(count(fire) >= 16, "the crack burns: " + fire);
        for (String row : fire) {
            assertFalse(row.substring(0, 5).contains("#") || row.substring(12).contains("#"), "only the crack burns: " + fire);
        }
    }

    @Test
    void theEndCoreAndTheFurnaceBurn() throws IOException {
        assertTrue(count(fire(FORGED, "end_core_front_active", "end_core_front_inactive")) >= 40);
        for (Path set : List.of(FORGED, LEGACY)) {
            assertTrue(count(fire(set, "seared_furnace_controller_front_active", "seared_furnace_controller_front_inactive")) >= 24, set.toString());
        }
    }
}
