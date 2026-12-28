package dev.gkissel.forgeweave.client.tierspread;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import javax.imageio.ImageIO;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import org.junit.jupiter.api.Test;

import net.minecraft.sounds.SoundEvent;

import dev.gkissel.forgeweave.block.SmelteryCore;

/** Every sheet the goo asks the block atlas for has to be drawn, listed there, and coloured for every tier. */
class GooSheetsTest {
    private static final Path ASSETS = root().resolve("src/main/resources/assets");
    private static final Path SHEETS = ASSETS.resolve("forgeweave/textures/tier_goo");
    private static final int SIZE = 16;

    private static Path root() {
        Path dir = Path.of("").toAbsolutePath();
        while (!Files.exists(dir.resolve("settings.gradle"))) {
            dir = dir.getParent();
        }
        return dir;
    }

    private static Set<String> wanted() {
        Set<String> names = new HashSet<>();
        for (String sheet : List.of("a", "b")) {
            for (int stage = 0; stage < GooSheets.STAGES; stage++) {
                names.add("dry_" + sheet + "_" + stage);
                for (String side : List.of("left", "right", "top", "bottom")) {
                    names.add("creep_" + side + "_" + sheet + "_" + stage);
                }
            }
            for (int frame = 0; frame < GooSheets.FRAMES; frame++) {
                names.add("full_" + sheet + "_" + frame);
            }
        }
        return names;
    }

    private static BufferedImage read(String name) throws IOException {
        return ImageIO.read(SHEETS.resolve(name + ".png").toFile());
    }

    @Test
    void theAtlasListsExactlyTheSheetsThereAre() throws IOException {
        JsonObject atlas = JsonParser.parseString(Files.readString(ASSETS.resolve("minecraft/atlases/blocks.json"))).getAsJsonObject();
        JsonObject goo = null;
        for (JsonElement source : atlas.getAsJsonArray("sources")) {
            if (source.getAsJsonObject().get("type").getAsString().equals("paletted_permutations")) {
                goo = source.getAsJsonObject();
            }
        }
        Set<String> listed = new HashSet<>();
        goo.getAsJsonArray("textures").forEach(name -> listed.add(name.getAsString().replace("forgeweave:tier_goo/", "")));
        assertEquals(wanted(), listed);
        for (String name : listed) {
            BufferedImage sheet = read(name);
            assertEquals(SIZE, sheet.getWidth(), name);
            assertEquals(SIZE, sheet.getHeight(), name);
        }
        int tones = read("palette/key").getWidth();
        for (SmelteryCore tier : SmelteryCore.values()) {
            assertTrue(goo.getAsJsonObject("permutations").has(tier.getSerializedName()), "no colours for " + tier);
            assertEquals(tones, read("palette/" + tier.getSerializedName()).getWidth(), "colours for " + tier);
        }
    }

    /** Any two covered blocks may lie side by side, whichever sheet and frame each is on. */
    @Test
    void coveredBlocksJoinWithoutASeam() throws IOException {
        BufferedImage first = read("full_a_0");
        for (String sheet : List.of("a", "b")) {
            for (int frame = 0; frame < GooSheets.FRAMES; frame++) {
                BufferedImage other = read("full_" + sheet + "_" + frame);
                for (int i = 0; i < SIZE; i++) {
                    for (int[] at : new int[][] {{i, 0}, {i, SIZE - 1}, {0, i}, {SIZE - 1, i}}) {
                        assertEquals(first.getRGB(at[0], at[1]), other.getRGB(at[0], at[1]), sheet + frame + " at " + at[0] + ", " + at[1]);
                    }
                }
            }
        }
    }

    /** The goo only ever grows while it comes in and only ever shrinks while it dries. */
    @Test
    void theStagesGoOneWay() throws IOException {
        for (String sheet : List.of("a", "b")) {
            for (String side : List.of("left", "right", "top", "bottom")) {
                for (int stage = 1; stage < GooSheets.STAGES; stage++) {
                    String name = "creep_" + side + "_" + sheet + "_";
                    assertTrue(covered(read(name + stage)) > covered(read(name + (stage - 1))), name + stage);
                }
            }
            for (int stage = 1; stage < GooSheets.STAGES; stage++) {
                String name = "dry_" + sheet + "_";
                assertTrue(covered(read(name + stage)) < covered(read(name + (stage - 1))), name + stage);
            }
        }
    }

    /** The maintainer asked for a different sound for each tier: no two may share one. */
    @Test
    void everyTierSoundsDifferent() {
        Map<SoundEvent, GooVoice> heard = new HashMap<>();
        for (GooVoice voice : GooVoice.values()) {
            for (List<GooVoice.Note> notes : List.of(voice.welling, voice.creeping, voice.bubbling, voice.drying)) {
                assertFalse(notes.isEmpty(), voice + " is silent somewhere");
                for (GooVoice.Note note : notes) {
                    GooVoice other = heard.putIfAbsent(note.sound(), voice);
                    assertTrue(other == null || other == voice, () -> voice + " and " + other + " both use " + note.sound().getLocation());
                }
            }
        }
    }

    private static int covered(BufferedImage sheet) {
        int pixels = 0;
        for (int y = 0; y < SIZE; y++) {
            for (int x = 0; x < SIZE; x++) {
                pixels += sheet.getRGB(x, y) >>> 24 == 255 ? 1 : 0;
            }
        }
        return pixels;
    }

    @Test
    void theOutlineOfADropGoesAllTheWayRound() {
        boolean[] solid = new boolean[SIZE * SIZE];
        for (int y = 4; y < 7; y++) {
            for (int x = 0; x < 2; x++) {
                solid[y * SIZE + x] = true;
            }
        }
        List<GooSheets.Rim> rims = List.of(GooSheets.outline(solid));
        assertEquals(4, rims.size());
        assertTrue(rims.contains(new GooSheets.Rim(GooSheets.Way.LEFT, 0, 0, 4, 7)));
        assertTrue(rims.contains(new GooSheets.Rim(GooSheets.Way.RIGHT, 2, 1, 4, 7)));
        assertTrue(rims.contains(new GooSheets.Rim(GooSheets.Way.UP, 4, 4, 0, 2)));
        assertTrue(rims.contains(new GooSheets.Rim(GooSheets.Way.DOWN, 7, 6, 0, 2)));
        assertTrue(rims.stream().filter(GooSheets.Rim::atEnd).count() == 1, "only the left one is where the sheet ends");
    }
}
