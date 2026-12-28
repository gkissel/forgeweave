package dev.gkissel.forgeweave.client.tierspread;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

import javax.imageio.ImageIO;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import org.junit.jupiter.api.Test;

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
        assertEquals("seared_pillar_top", IdleBricks.stillName("block/seared_pillar_top"));
    }
}
