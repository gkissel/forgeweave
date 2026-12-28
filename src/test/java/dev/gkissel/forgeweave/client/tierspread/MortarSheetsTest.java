package dev.gkissel.forgeweave.client.tierspread;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

import javax.imageio.ImageIO;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import org.junit.jupiter.api.Test;

import net.minecraft.sounds.SoundEvent;

import dev.gkissel.forgeweave.block.SmelteryCore;

/**
 * Every wall texture that has tiers needs a mask of its joints and a sheet of its bricks, or it changes like a
 * plain brick would. {@code scripts/generate_mortar_masks.py} draws both.
 */
class MortarSheetsTest {
    private static final Path ASSETS = root().resolve("src/main/resources/assets");
    private static final Path TEXTURES = ASSETS.resolve("forgeweave/textures");
    private static final int SIZE = 16;
    private static final int HEATS = 4;
    private static final int TONES = 5;

    private static Path root() {
        Path dir = Path.of("").toAbsolutePath();
        while (!Files.exists(dir.resolve("settings.gradle"))) {
            dir = dir.getParent();
        }
        return dir;
    }

    private static BufferedImage read(String name) throws IOException {
        return ImageIO.read(TEXTURES.resolve(name + ".png").toFile());
    }

    private static boolean[] solid(String name) throws IOException {
        BufferedImage sheet = read(name);
        assertEquals(SIZE, sheet.getWidth(), name);
        assertEquals(SIZE, sheet.getHeight(), name);
        boolean[] cells = new boolean[SIZE * SIZE];
        for (int i = 0; i < cells.length; i++) {
            cells[i] = sheet.getRGB(i % SIZE, i / SIZE) >>> 24 > 127;
        }
        return cells;
    }

    /** The patterns that come in every tier, by the name of their standard texture. */
    private static Set<String> patterns() throws IOException {
        Set<String> names = new HashSet<>();
        for (String folder : List.of("block", "derived/block")) {
            try (Stream<Path> files = Files.list(TEXTURES.resolve(folder))) {
                files.map(file -> file.getFileName().toString()).filter(name -> name.endsWith("_nether.png"))
                        .map(name -> name.substring(0, name.length() - "_nether.png".length()))
                        .filter(name -> Files.exists(TEXTURES.resolve(folder).resolve(name + ".png"))
                                && Files.exists(TEXTURES.resolve(folder).resolve(name + "_end.png")))
                        .forEach(names::add);
            }
        }
        return names;
    }

    @Test
    void everyPatternHasItsJointsAndItsBricks() throws IOException {
        Set<String> patterns = patterns();
        assertTrue(patterns.size() > 40, "found only " + patterns.size() + " patterns");
        for (String name : patterns) {
            assertTrue(Files.exists(TEXTURES.resolve("mortar/" + name + ".png")), "no joints for " + name + ": run scripts/generate_mortar_masks.py --masks");
            boolean[] joints = solid("mortar/" + name);
            boolean[] brick = solid("mortar_heat/" + name);
            int mortar = 0;
            for (int i = 0; i < joints.length; i++) {
                assertFalse(joints[i] && brick[i], name + " has mortar and brick on pixel " + i);
                mortar += joints[i] ? 1 : 0;
            }
            assertTrue(mortar > 0, name + " has no mortar at all, so the metal can never get in");
        }
    }

    @Test
    void theAtlasColoursEveryBrickForEveryTierAndHeat() throws IOException {
        JsonObject atlas = JsonParser.parseString(Files.readString(ASSETS.resolve("minecraft/atlases/blocks.json"))).getAsJsonObject();
        JsonObject bricks = null;
        boolean mortar = false;
        for (JsonElement source : atlas.getAsJsonArray("sources")) {
            JsonObject one = source.getAsJsonObject();
            mortar |= one.has("source") && one.get("source").getAsString().equals("mortar");
            bricks = one.get("type").getAsString().equals("paletted_permutations") ? one : bricks;
        }
        assertTrue(mortar, "the masks are not in the atlas");
        Set<String> listed = new HashSet<>();
        bricks.getAsJsonArray("textures").forEach(name -> listed.add(name.getAsString().replace("forgeweave:mortar_heat/", "")));
        assertEquals(patterns(), listed);
        for (SmelteryCore tier : SmelteryCore.values()) {
            for (String metal : List.of("white", "hot", "glowing")) {
                solid("mortar/" + metal + "_" + tier.getSerializedName());
            }
            for (int heat = 1; heat <= HEATS; heat++) {
                String name = tier.getSerializedName() + "_" + heat;
                assertTrue(bricks.getAsJsonObject("permutations").has(name), "the atlas has no " + name);
                assertEquals(TONES, read("mortar_heat/palette/" + name).getWidth(), name);
            }
        }
    }

    /** The fire takes its colour from the tier's brick: a new brick needs the script run again. */
    @Test
    void theFireMatchesTheMortar() throws IOException {
        boolean[] joints = solid("mortar/seared_bricks");
        for (String tier : List.of("nether", "end", "deep")) {
            BufferedImage brick = read("derived/block/seared_bricks_" + tier);
            double x = 0.0;
            double y = 0.0;
            for (int i = 0; i < joints.length; i++) {
                if (joints[i]) {
                    float[] hsv = hsv(brick.getRGB(i % SIZE, i / SIZE));
                    double weight = Math.pow(hsv[1], 3) * hsv[2];
                    x += Math.cos(hsv[0] * 2.0 * Math.PI) * weight;
                    y += Math.sin(hsv[0] * 2.0 * Math.PI) * weight;
                }
            }
            double mortar = Math.toDegrees(Math.atan2(y, x));
            double fire = hsv(read("mortar_heat/palette/" + tier).getRGB(2, 0))[0] * 360.0;
            double apart = Math.abs(((fire - mortar) % 360.0 + 540.0) % 360.0 - 180.0);
            assertTrue(apart < 25.0, "the fire of " + tier + " is " + Math.round(apart) + " degrees off its mortar: run scripts/generate_mortar_masks.py");
        }
    }

    private static float[] hsv(int rgb) {
        return Color.RGBtoHSB(rgb >> 16 & 255, rgb >> 8 & 255, rgb & 255, null);
    }

    /** A brick heats from its joints to its middle, and a thin one all at once. */
    @Test
    void heatClosesInOnEveryBrick() throws IOException {
        for (String name : patterns()) {
            boolean[] joints = solid("mortar/" + name);
            boolean[] brick = solid("mortar_heat/" + name);
            byte[] heats = Joints.heats(joints, brick);
            for (int i = 0; i < heats.length; i++) {
                assertEquals(brick[i], heats[i] > 0, name + " pixel " + i);
                assertTrue(heats[i] <= Joints.THIN, name + " pixel " + i);
            }
        }
        byte[] plain = Joints.heats(solid("mortar/seared_bricks"), solid("mortar_heat/seared_bricks"));
        assertTrue(plain[3 * SIZE + 7] > plain[SIZE - 2], "the middle of the upper brick should follow its corner");
    }

    /** Hot from the edges in, cool from the middle out, and nothing left over at the end. */
    @Test
    void everyStepHeatsAndCools() {
        for (int step = 1; step <= Joints.THIN; step++) {
            int hottest = 0;
            int turns = 0;
            int before = 0;
            for (float since = 0.0F; since < 40.0F; since += 0.25F) {
                int heat = MortarFlow.heat(step, since);
                if (heat < before) {
                    turns++;
                } else if (heat > before) {
                    assertEquals(0, turns, "step " + step + " heats up again after it began to cool");
                }
                hottest = Math.max(hottest, heat);
                before = heat;
            }
            assertTrue(hottest > 0, "step " + step + " never glows");
            assertEquals(0, before, "step " + step + " never cools");
        }
        assertEquals(0, MortarFlow.heat(0, 12.0F), "what is no brick never glows");
    }

    /** The maintainer asked for a foundry with its own sound for each tier, and nothing slimy. */
    @Test
    void everyTierSoundsDifferentAndNoneIsWet() {
        Map<SoundEvent, ForgeVoice> heard = new HashMap<>();
        for (ForgeVoice voice : ForgeVoice.values()) {
            for (List<ForgeVoice.Note> notes : List.of(voice.pouring, voice.running, voice.ringing, voice.hissing, voice.setting, voice.done)) {
                assertFalse(notes.isEmpty(), voice + " is silent somewhere");
                for (ForgeVoice.Note note : notes) {
                    String name = note.sound().getLocation().getPath();
                    ForgeVoice other = heard.putIfAbsent(note.sound(), voice);
                    assertTrue(other == null || other == voice, () -> voice + " and " + other + " both use " + name);
                    for (String wet : List.of("slime", "honey", "mud", "squish", "sculk", "bubble", "water", "bucket")) {
                        assertFalse(name.contains(wet), voice + " uses " + name);
                    }
                }
            }
        }
    }
}
