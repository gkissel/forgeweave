package dev.gkissel.forgeweave.client.tierspread;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.IntUnaryOperator;
import java.util.stream.Stream;

import javax.imageio.ImageIO;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import org.junit.jupiter.api.Test;

import net.minecraft.resources.ResourceLocation;

/** The strips {@code scripts/generate_idle_bricks.py} draws have to fit the still textures they move. */
class IdleStripsTest {
    private static final Path TEXTURES = root().resolve("src/main/resources/assets/forgeweave/textures");
    private static final int SIZE = 16;

    private static Path root() {
        Path dir = Path.of("").toAbsolutePath();
        while (!Files.exists(dir.resolve("settings.gradle"))) {
            dir = dir.getParent();
        }
        return dir;
    }

    private static List<Path> strips() throws IOException {
        try (Stream<Path> files = Files.list(TEXTURES.resolve("block/idle"))) {
            return files.filter(file -> file.toString().endsWith(".png")).sorted().toList();
        }
    }

    private static String name(Path strip) {
        return strip.getFileName().toString().replace(".png", "");
    }

    private static BufferedImage still(String strip) throws IOException {
        String name = IdleBricks.stillName(IdleBricks.FOLDER + strip) + ".png";
        Path derived = TEXTURES.resolve("derived/block").resolve(name);
        return ImageIO.read((Files.exists(derived) ? derived : TEXTURES.resolve("block").resolve(name)).toFile());
    }

    @Test
    void aStripKeepsTheBrickStillAndOnlyItsMortarMoves() throws IOException {
        for (Path strip : strips()) {
            BufferedImage moving = ImageIO.read(strip.toFile());
            BufferedImage still = still(name(strip));
            assertEquals(SIZE, moving.getWidth(), name(strip));
            assertEquals(0, moving.getHeight() % SIZE, name(strip));
            int moves = 0;
            for (int i = 0; i < SIZE * SIZE; i++) {
                int x = i % SIZE;
                int y = i / SIZE;
                Set<Integer> shown = new HashSet<>();
                for (int frame = 0; frame < moving.getHeight(); frame += SIZE) {
                    shown.add(moving.getRGB(x, y + frame));
                }
                if (shown.size() > 1) {
                    moves++;
                } else if (still.getRGB(x, y) >>> 24 != 0) {
                    // IdleBricks takes any other difference for a resource pack's brick, and leaves it still.
                    assertEquals(Set.of(still.getRGB(x, y)), shown, name(strip) + " at " + x + ", " + y);
                }
            }
            assertTrue(moves > 0, name(strip) + " does not move");
            assertTrue(moves < SIZE * SIZE / 2, name(strip) + " moves all over");
        }
    }

    @Test
    void jointsThatGoOnInTheNextBlockHaveTheStillColourThere() throws IOException {
        BufferedImage mask = ImageIO.read(TEXTURES.resolve("mortar/seared_bricks.png").toFile());
        for (Path strip : strips()) {
            if (!name(strip).matches("seared_bricks_(nether|end)_\\d+")) {
                continue;
            }
            BufferedImage moving = ImageIO.read(strip.toFile());
            BufferedImage still = still(name(strip));
            int rows = 0;
            for (int y = 0; y < SIZE; y++) {
                if (mask.getRGB(0, y) >>> 24 > 127 && mask.getRGB(SIZE - 1, y) >>> 24 > 127 && alike(still.getRGB(0, y), still.getRGB(SIZE - 1, y))) {
                    rows++;
                    for (int x : new int[] {0, SIZE - 1}) {
                        for (int frame = 0; frame < moving.getHeight(); frame += SIZE) {
                            assertEquals(still.getRGB(x, y), moving.getRGB(x, y + frame), name(strip) + " at " + x + ", " + y);
                        }
                    }
                }
            }
            assertTrue(rows > 0, name(strip));
        }
    }

    /** The mask holds for every tier, so in some one side of a row is mortar and the other brick. Then nothing crosses. */
    private static boolean alike(int one, int other) {
        Color a = new Color(one);
        Color b = new Color(other);
        return Math.abs(a.getRed() - b.getRed()) + Math.abs(a.getGreen() - b.getGreen()) + Math.abs(a.getBlue() - b.getBlue()) < 150;
    }

    @Test
    void noTwoStripsOfATextureKeepStep() throws IOException {
        Set<String> seen = new HashSet<>();
        for (Path strip : strips()) {
            JsonObject animation = JsonParser.parseString(Files.readString(Path.of(strip + ".mcmeta"))).getAsJsonObject().getAsJsonObject("animation");
            int time = animation.get("frametime").getAsInt();
            int loop = 0;
            if (animation.has("frames")) {
                for (var frame : animation.getAsJsonArray("frames")) {
                    loop += frame.isJsonObject() ? frame.getAsJsonObject().get("time").getAsInt() : time;
                }
            } else {
                loop = ImageIO.read(strip.toFile()).getHeight() / SIZE * time;
            }
            assertTrue(loop >= 100, name(strip) + " repeats after " + loop + " ticks");
            assertTrue(seen.add(IdleBricks.stillName(IdleBricks.FOLDER + name(strip)) + " " + loop), name(strip) + " has the loop of another");
        }
        assertNotEquals(0, seen.size());
    }

    @Test
    void aStripGoesByTheNameOfItsTexture() {
        assertEquals("seared_bricks_nether", IdleBricks.stillName("block/idle/seared_bricks_nether_3"));
        assertEquals("seared_bricks", IdleBricks.stillName("block/idle/seared_bricks_10"));
        assertEquals("nether_core_front_active", IdleBricks.stillName("block/idle/nether_core_front_active_heating_1"));
        assertEquals("seared_pillar_top", IdleBricks.stillName("block/seared_pillar_top"));
    }

    /** Only a core that heats has fire that moves: the strips of an idle one leave its mouth alone. */
    @Test
    void theFireInACoresMouthOnlyMovesWhileItHeats() throws IOException {
        for (String front : List.of("standard_core_front", "nether_core_front", "nether_core_v2_front", "end_core_front", "deep_core_front")) {
            BufferedImage lit = still(front + "_active_1");
            BufferedImage dark = still(front.replace("_v2", "") + "_inactive_1");
            int[] heating = pixels(ImageIO.read(TEXTURES.resolve("block/idle/" + front + "_active_heating_1.png").toFile()));
            Path idle = TEXTURES.resolve("block/idle/" + front + "_active_1.png");
            int moves = 0;
            for (int i = 0; i < SIZE * SIZE; i++) {
                if (lit.getRGB(i % SIZE, i / SIZE) != dark.getRGB(i % SIZE, i / SIZE)) {
                    moves += rests(heating, i) ? 0 : 1;
                    assertTrue(!Files.exists(idle) || rests(pixels(ImageIO.read(idle.toFile())), i), front + " burns while idle");
                }
            }
            assertTrue(moves >= 16, front + " moves " + moves + " pixels of its fire");
        }
    }

    private static int[] pixels(BufferedImage image) {
        return image.getRGB(0, 0, image.getWidth(), image.getHeight(), null, 0, image.getWidth());
    }

    private static int[] recoloured(int[] pixels, IntUnaryOperator change) {
        return Arrays.stream(pixels).map(change).toArray();
    }

    @Test
    void everyStripFitsTheTextureItIsShippedWith() throws IOException {
        for (Path strip : strips()) {
            assertTrue(IdleBricks.fits(pixels(still(name(strip))), pixels(ImageIO.read(strip.toFile()))), name(strip));
        }
    }

    @Test
    void aStripDoesNotFitAResourcePacksTexture() throws IOException {
        for (Path strip : strips()) {
            int[] still = pixels(still(name(strip)));
            int[] moving = pixels(ImageIO.read(strip.toFile()));
            assertFalse(IdleBricks.fits(recoloured(still, pixel -> pixel ^ 0x808080), moving), name(strip) + " in other colours");
            // the smallest change a pack can make, and only where the strip never moves
            int[] touched = still.clone();
            for (int i = 0; i < touched.length; i++) {
                if (touched[i] >>> 24 != 0 && rests(moving, i)) {
                    touched[i] ^= 1;
                    break;
                }
            }
            assertFalse(IdleBricks.fits(touched, moving), name(strip) + " with one other pixel");
        }
    }

    @Test
    void aPackThatOnlyRecoloursTheMortarIsNoticed() throws IOException {
        for (Path strip : strips()) {
            int[] still = pixels(still(name(strip)));
            int[] moving = pixels(ImageIO.read(strip.toFile()));
            for (int i = 0; i < still.length; i++) {
                if (!rests(moving, i)) {
                    still[i] ^= 0x808080;
                }
            }
            assertFalse(IdleBricks.fits(still, moving), name(strip));
        }
    }

    @Test
    void aStripDoesNotFitATextureOfAnotherSizeOrOneThatMovesItself() throws IOException {
        BufferedImage still = still("seared_bricks_nether_1");
        BufferedImage large = new BufferedImage(2 * SIZE, 2 * SIZE, BufferedImage.TYPE_INT_ARGB);
        for (int i = 0; i < 4 * SIZE * SIZE; i++) {
            large.setRGB(i % (2 * SIZE), i / (2 * SIZE), still.getRGB(i % (2 * SIZE) / 2, i / (2 * SIZE) / 2));
        }
        for (Path strip : strips()) {
            if (name(strip).startsWith("seared_bricks_nether_")) {
                int[] moving = pixels(ImageIO.read(strip.toFile()));
                assertFalse(IdleBricks.fits(pixels(large), moving), name(strip) + " on a 32x texture");
                assertFalse(IdleBricks.fits(moving, moving), name(strip) + " on a texture with frames");
            }
        }
    }

    private static boolean rests(int[] strip, int pixel) {
        for (int at = pixel; at < strip.length; at += SIZE * SIZE) {
            if (strip[at] != strip[pixel]) {
                return false;
            }
        }
        return true;
    }

    @Test
    void onlyOurOwnStripsAreTakenFromTheAtlas() {
        assertTrue(IdleBricks.isStrip(ResourceLocation.fromNamespaceAndPath("forgeweave", "block/idle/seared_bricks_1")));
        assertFalse(IdleBricks.isStrip(ResourceLocation.fromNamespaceAndPath("othermod", "block/idle/seared_bricks_1")));
        assertFalse(IdleBricks.isStrip(ResourceLocation.fromNamespaceAndPath("forgeweave", "block/molten_metal")));
        assertFalse(IdleBricks.isStrip(ResourceLocation.withDefaultNamespace("block/water_still")));
    }
}
