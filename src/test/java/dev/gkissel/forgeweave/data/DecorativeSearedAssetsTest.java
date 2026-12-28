package dev.gkissel.forgeweave.data;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Stream;

import javax.imageio.ImageIO;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import dev.gkissel.forgeweave.block.ForgeweaveBlocks;
import dev.gkissel.forgeweave.block.SearedLook;

/** The files behind issue #1476's thirteen decorative seared blocks: states, models, textures and names. */
class DecorativeSearedAssetsTest {

    private static final List<String> TIERS = List.of("standard", "nether", "end", "deep");
    private static final Path ROOT = projectRoot();
    private static final Path GENERATED = ROOT.resolve("src/generated/resources/assets/forgeweave");
    private static final Path TEXTURES = ROOT.resolve("src/main/resources/assets/forgeweave/textures");

    @BeforeAll
    static void bootstrapMinecraft() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static Path projectRoot() {
        for (Path dir = Path.of("").toAbsolutePath(); dir != null; dir = dir.getParent()) {
            if (Files.exists(dir.resolve("settings.gradle"))) {
                return dir;
            }
        }
        throw new AssertionError("could not locate the project root");
    }

    private static List<String> names() {
        return ForgeweaveBlocks.DECORATIVE_SEARED.stream().map(block -> block.getId().getPath()).toList();
    }

    private static JsonObject read(Path file) throws IOException {
        assertTrue(Files.isRegularFile(file), "missing " + ROOT.relativize(file));
        return JsonParser.parseString(Files.readString(file)).getAsJsonObject();
    }

    private static JsonObject variants(String name) throws IOException {
        return read(GENERATED.resolve("blockstates/" + name + ".json")).getAsJsonObject("variants");
    }

    /** The {@code forgeweave:block/...} models one variant can show; more than one when it is weighted. */
    private static List<String> models(JsonElement variant) {
        List<String> models = new ArrayList<>();
        for (JsonElement entry : variant.isJsonArray() ? variant.getAsJsonArray() : List.of(variant)) {
            models.add(entry.getAsJsonObject().get("model").getAsString().replace("forgeweave:", ""));
        }
        return models;
    }

    /** Every model a state names exists, and so does every texture it names, at 16x16 and in that tier's art. */
    @Test
    void everyTierOfEveryBlockHasItsModelsAndTextures() throws IOException {
        assertEquals(13, names().size());
        Set<Path> textures = new TreeSet<>();
        for (String name : names()) {
            JsonObject variants = variants(name);
            for (String tier : TIERS) {
                List<String> keys = variants.keySet().stream().filter(key -> key.contains("tier=" + tier)).toList();
                assertEquals(name.equals("seared_pillar") ? 3 : 1, keys.size(), name + " at " + tier);
                for (String key : keys) {
                    for (String model : models(variants.get(key))) {
                        JsonObject slots = read(GENERATED.resolve("models/" + model + ".json")).getAsJsonObject("textures");
                        for (String slot : slots.keySet()) {
                            String texture = slots.get(slot).getAsString().replace("forgeweave:", "");
                            assertEquals(!tier.equals("standard"), texture.endsWith("_" + tier), key + " shows " + texture);
                            textures.add(TEXTURES.resolve(texture + ".png"));
                        }
                    }
                }
            }
            read(GENERATED.resolve("models/item/" + name + ".json"));
            read(GENERATED.resolve("items/" + name + ".json"));
        }
        assertEquals(68, textures.size(), "twelve blocks, the pillar's top and four runes instead of one, in four tiers");
        for (Path texture : textures) {
            assertTrue(Files.isRegularFile(texture), "missing " + ROOT.relativize(texture));
            BufferedImage image = ImageIO.read(texture.toFile());
            assertEquals(16, image.getWidth(), texture.toString());
            assertEquals(16, image.getHeight(), texture.toString());
        }
    }

    /** One state per look with four letters of the same weight: the block's position picks one. */
    @Test
    void aRuneBlockPicksOneOfFourLetters() throws IOException {
        JsonObject variants = variants("seared_runes");
        assertEquals(SearedLook.values().length, variants.size(), "the letter is no blockstate property");
        for (String key : variants.keySet()) {
            assertEquals(4, Set.copyOf(models(variants.get(key))).size(), key);
            variants.getAsJsonArray(key).forEach(entry ->
                    assertFalse(entry.getAsJsonObject().has("weight"), "every letter is as likely as the others"));
        }
    }

    @Test
    void theRopeTrimWearsTheFrameAboveAndBelow() throws IOException {
        for (String tier : List.of("", "_nether", "_end", "_deep")) {
            JsonObject slots = read(GENERATED.resolve("models/block/seared_rope_trim" + tier + ".json")).getAsJsonObject("textures");
            assertEquals("forgeweave:block/seared_frame" + tier, slots.get("end").getAsString());
        }
    }

    @Test
    void everyBlockHasANameAndAMeltingRecipe() throws IOException {
        JsonObject lang = read(GENERATED.resolve("lang/en_us.json"));
        JsonObject bricks = melting("seared_bricks");
        for (String name : names()) {
            assertTrue(lang.has("block.forgeweave." + name), "no name for " + name);
            JsonObject melting = melting(name);
            assertEquals("forgeweave:" + name, melting.get("input").getAsString());
            assertEquals(bricks.get("fluid"), melting.get("fluid"), name);
            assertEquals(bricks.get("amount"), melting.get("amount"), name);
        }
    }

    private static JsonObject melting(String name) throws IOException {
        return read(ROOT.resolve("src/main/resources/data/forgeweave/forgeweave/melting_recipe/" + name + ".json"));
    }

    /** The Legacy pack is Tinkers'-native art only; these are Forgeweave's own. */
    @Test
    void theLegacyPackHasNoneOfThem() throws IOException {
        try (Stream<Path> files = Files.walk(ROOT.resolve("src/main/resources/resourcepacks/legacy"))) {
            assertEquals(List.of(), files.map(file -> file.getFileName().toString())
                    .filter(file -> names().stream().anyMatch(file::startsWith)).toList());
        }
    }
}
