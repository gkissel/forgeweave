package dev.gkissel.forgeweave.block;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import javax.imageio.ImageIO;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import org.junit.jupiter.api.Test;

/** What the coil of the energized tank shows, and the models and textures it shows it with. */
class EnergizedTankLookTest {
    private static final int FULL = 100_000;
    private static final int SIZE = 16;
    private static final Path MODELS = root().resolve("src/generated/resources/assets/forgeweave/models");
    private static final Path TEXTURES = root().resolve("src/main/resources/assets/forgeweave/textures");

    private static Path root() {
        Path dir = Path.of("").toAbsolutePath();
        while (!Files.exists(dir.resolve("settings.gradle"))) {
            dir = dir.getParent();
        }
        return dir;
    }

    @Test
    void aTurnLightsUpForEachFifthOfTheBuffer() {
        assertEquals(0, EnergizedTankBlock.turnsLit(0, 0, FULL));
        assertEquals(1, EnergizedTankBlock.turnsLit(0, 20_000, FULL));
        assertEquals(2, EnergizedTankBlock.turnsLit(0, 40_000, FULL));
        assertEquals(3, EnergizedTankBlock.turnsLit(0, 60_000, FULL));
        assertEquals(4, EnergizedTankBlock.turnsLit(0, 80_000, FULL));
        assertEquals(5, EnergizedTankBlock.turnsLit(0, FULL, FULL));
        assertEquals(5, EnergizedTankBlock.turnsLit(0, FULL, FULL / 10), "a buffer filled before the option was lowered is full");
        assertEquals(0, EnergizedTankBlock.turnsLit(5, 0, FULL));
    }

    /** Every change builds a chunk section again, so filling and draining a tank may change it five times each. */
    @Test
    void fillingAndDrainingChangeItOnceForEachTurn() {
        int shown = 0;
        int changes = 0;
        for (int energy = 0; energy <= FULL; energy += 130) {
            int next = EnergizedTankBlock.turnsLit(shown, energy, FULL);
            changes += next == shown ? 0 : 1;
            shown = next;
        }
        assertEquals(EnergizedTankBlock.TURNS, shown);
        assertEquals(EnergizedTankBlock.TURNS, changes);
        for (int energy = FULL; energy >= 0; energy -= 130) {
            int next = EnergizedTankBlock.turnsLit(shown, energy, FULL);
            changes += next == shown ? 0 : 1;
            shown = next;
        }
        assertEquals(0, shown);
        assertEquals(2 * EnergizedTankBlock.TURNS, changes);
    }

    @Test
    void aTankOnABoundaryDoesNotFlicker() {
        for (int energy = 500; energy < FULL; energy += 100) {
            int shown = EnergizedTankBlock.turnsLit(EnergizedTankBlock.turnsLit(0, energy, FULL), energy + 1_000, FULL);
            int changes = 0;
            for (int i = 0; i < 20; i++) { // a payment, and a cable that makes up for it
                int next = EnergizedTankBlock.turnsLit(shown, energy + (i % 2) * 1_000, FULL);
                changes += next == shown ? 0 : 1;
                shown = next;
            }
            assertTrue(changes <= 1, "changes " + changes + " times around " + energy);
        }
    }

    private static BufferedImage texture(String name) throws IOException {
        return ImageIO.read(TEXTURES.resolve(name.replace("forgeweave:", "") + ".png").toFile());
    }

    private static JsonObject json(Path file) throws IOException {
        return JsonParser.parseString(Files.readString(file)).getAsJsonObject();
    }

    @Test
    void everyStateHasAModelWhoseTexturesExist() throws IOException {
        JsonObject variants = json(MODELS.resolve("../blockstates/energized_tank.json")).getAsJsonObject("variants");
        assertEquals(6 * 2 * 2 * SmelteryCore.values().length, variants.size());
        Set<String> looks = new HashSet<>();
        for (Map.Entry<String, JsonElement> variant : variants.entrySet()) {
            String model = variant.getValue().getAsJsonObject().get("model").getAsString();
            looks.add(model);
            JsonObject child = json(MODELS.resolve(model.replace("forgeweave:", "") + ".json"));
            Set<String> given = new HashSet<>();
            for (Map.Entry<String, JsonElement> texture : child.getAsJsonObject("textures").entrySet()) {
                given.add("#" + texture.getKey());
                assertTrue(Files.exists(TEXTURES.resolve(texture.getValue().getAsString().replace("forgeweave:", "") + ".png")),
                        model + " has no " + texture.getValue());
            }
            for (JsonElement element : json(MODELS.resolve(child.get("parent").getAsString().replace("forgeweave:", "") + ".json"))
                    .getAsJsonArray("elements")) {
                element.getAsJsonObject().getAsJsonObject("faces").entrySet().forEach(face -> assertTrue(
                        given.contains(face.getValue().getAsJsonObject().get("texture").getAsString()), model + " lacks " + face.getValue()));
            }
        }
        assertEquals((1 + 3 * EnergizedTankBlock.TURNS) * SmelteryCore.values().length, looks.size());
    }

    @Test
    void theItemIsAChargedTank() throws IOException {
        JsonObject item = json(MODELS.resolve("item/energized_tank.json"));
        assertTrue(item.has("parent"), "the item has no model: " + item);
        assertEquals("forgeweave:block/energized_tank/standard_lit_" + EnergizedTankBlock.TURNS, item.get("parent").getAsString());
    }

    /** The coil's faces are smaller than the stone's, so in one plane their depths round apart and the two flicker. */
    @Test
    void theCoilIsInFrontOfTheStone() throws IOException {
        for (int turns = 0; turns <= EnergizedTankBlock.TURNS; turns++) {
            JsonObject template = json(MODELS.resolve("block/template_energized_tank_" + turns + ".json"));
            for (JsonElement each : template.getAsJsonArray("elements")) {
                JsonObject element = each.getAsJsonObject();
                for (Map.Entry<String, JsonElement> face : element.getAsJsonObject("faces").entrySet()) {
                    String texture = face.getValue().getAsJsonObject().get("texture").getAsString();
                    if (texture.equals("#side") || texture.equals("#top")) {
                        continue;
                    }
                    boolean far = List.of("up", "south", "east").contains(face.getKey());
                    int axis = switch (face.getKey()) {
                        case "east", "west" -> 0;
                        case "up", "down" -> 1;
                        default -> 2;
                    };
                    float at = element.getAsJsonArray(far ? "to" : "from").get(axis).getAsFloat();
                    float lift = far ? at - SIZE : -at;
                    assertTrue(lift >= 0.05F && lift <= 0.2F, turns + " turns, " + face.getKey() + " is " + lift + " in front");
                }
            }
        }
    }

    /** The coil is a layer of its own: in the stone it would stop with the bricks' idle strips, and take their heat. */
    @Test
    void theStoneLeavesTheCoilOut() throws IOException {
        for (String face : List.of("side", "top")) {
            BufferedImage heat = texture("mortar_heat/energized_tank_" + face);
            BufferedImage joints = texture("mortar/energized_tank_" + face);
            BufferedImage coil = texture("block/energized_coil/standard_" + face + "_lit");
            for (int i = 0; i < SIZE * SIZE; i++) {
                int x = i % SIZE;
                int y = i / SIZE;
                boolean warm = heat.getRGB(x, y) >>> 24 > 127 || joints.getRGB(x, y) >>> 24 > 127;
                assertFalse(warm && coil.getRGB(x, y) >>> 24 > 127, face + " heats the coil at " + x + ", " + y);
            }
        }
        BufferedImage none = texture("mortar/energized_coil");
        for (int i = 0; i < SIZE * SIZE; i++) {
            assertEquals(0, none.getRGB(i % SIZE, i / SIZE) >>> 24, "metal would run across the coil");
        }
    }

    /** The wall runs through the four corners: same brick, same joints, and the metal and the heat go on there. */
    @Test
    void theCornersAreTheTiersBrick() throws IOException {
        for (String face : List.of("side", "top")) {
            for (String sheet : List.of("mortar/", "mortar_heat/")) {
                BufferedImage tank = texture(sheet + "energized_tank_" + face);
                BufferedImage brick = texture(sheet + "seared_bricks");
                corners((x, y) -> assertEquals(brick.getRGB(x, y) >>> 24, tank.getRGB(x, y) >>> 24, sheet + face + " at " + x + ", " + y));
            }
            for (String tier : List.of("", "_nether", "_end", "_deep")) {
                BufferedImage tank = texture("block/energized_tank_" + face + tier);
                BufferedImage brick = texture("derived/block/seared_bricks" + tier);
                corners((x, y) -> assertEquals(brick.getRGB(x, y), tank.getRGB(x, y), face + tier + " at " + x + ", " + y));
            }
        }
    }

    private interface Pixel {
        void at(int x, int y);
    }

    private static void corners(Pixel pixel) {
        for (int x : new int[] {0, 1, 2, 3, 12, 13, 14, 15}) {
            for (int y : new int[] {0, 1, 2, 3, 12, 13, 14, 15}) {
                pixel.at(x, y);
            }
        }
    }

    /** The Deep's overdrive burns like soul fire: nothing in it is yellow or orange. */
    @Test
    void theDeepBurnsBlue() throws IOException {
        for (String face : List.of("side", "top")) {
            BufferedImage strip = texture("block/energized_coil/deep_" + face + "_overdrive");
            for (int y = 0; y < strip.getHeight(); y++) {
                for (int x = 0; x < SIZE; x++) {
                    Color colour = new Color(strip.getRGB(x, y), true);
                    assertTrue(colour.getAlpha() == 0 || colour.getBlue() >= colour.getGreen() && colour.getGreen() >= colour.getRed(),
                            face + " at " + x + ", " + y + ": " + colour);
                }
            }
        }
    }
}
