package dev.gkissel.forgeweave.data;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.properties.EnumProperty;

import net.neoforged.neoforge.registries.DeferredHolder;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import dev.gkissel.forgeweave.block.ForgeweaveBlocks;
import dev.gkissel.forgeweave.block.SearedLook;
import dev.gkissel.forgeweave.block.SearedTier;
import dev.gkissel.forgeweave.block.SmelteryCore;
import dev.gkissel.forgeweave.item.ForgeweaveItems;
import dev.gkissel.forgeweave.item.SearedLookItem;

/** Every block that can keep a {@link SearedLook} has a model, a texture, an item model and a name for each one. */
class SearedLookAssetsTest {
    private static final Path ROOT = LocalizationAuditTest.projectRoot();
    private static final Path GENERATED = ROOT.resolve("src/generated/resources/assets/forgeweave");
    private static final Path ASSETS = ROOT.resolve("src/main/resources/assets/forgeweave");

    @BeforeAll
    static void bootstrapMinecraft() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static List<DeferredHolder<Item, ? extends Item>> items() {
        return ForgeweaveItems.ITEMS.getEntries().stream().filter(item -> item.get() instanceof SearedLookItem).toList();
    }

    private static JsonObject read(Path file) throws IOException {
        assertTrue(Files.isRegularFile(file), "missing " + ROOT.relativize(file));
        return JsonParser.parseString(Files.readString(file)).getAsJsonObject();
    }

    @Test
    void theFirstFourLooksAreWhatTheFourCoresPaint() {
        for (SmelteryCore tier : SmelteryCore.values()) {
            SearedLook look = SearedLook.painted(tier);
            assertEquals(tier.getSerializedName(), look.getSerializedName(), "the name an older world saved");
            assertEquals(tier, look.tier());
            assertTrue(!look.kept());
        }
        assertEquals(SearedLook.values().length - SmelteryCore.values().length, SearedLook.KEPT.size());
    }

    /**
     * What the looks cost in block states. A wall block has one per look and facing or axis, 43 of those over
     * 32 blocks. The 12 stairs with 80 states each and the 12 slabs with 6 leave out the kept Standard look and
     * the painted ones, so they have a state per look a player can tell apart.
     */
    @Test
    void whatTheLooksCostInBlockStates() {
        assertEquals(32 + 12 + 12, items().size());
        assertEquals(43 * SearedLook.values().length, states(SearedTier.LOOK));
        assertEquals((12 * 80 + 12 * 6) * SearedLook.KEPT.size(), states(SearedTier.TRIM_LOOK));
        for (Block machine : List.of(ForgeweaveBlocks.SEARED_CHANNEL.get(), ForgeweaveBlocks.FAUCET.get(),
                ForgeweaveBlocks.SEARED_CASTER.get(), ForgeweaveBlocks.ENERGIZED_TANK.get())) {
            assertTrue(machine.defaultBlockState().hasProperty(SearedTier.TIER), machine + " has no states to spare for looks");
        }
    }

    private static int states(EnumProperty<SearedLook> property) {
        return items().stream().map(item -> ((BlockItem) item.get()).getBlock())
                .filter(block -> block.defaultBlockState().hasProperty(property))
                .mapToInt(block -> block.getStateDefinition().getPossibleStates().size()).sum();
    }

    @Test
    void everyLookOfEveryBlockHasAModelATextureAndAnItemModel() throws IOException {
        Set<String> textures = new TreeSet<>();
        for (var item : items()) {
            String name = item.getId().getPath();
            JsonObject variants = read(GENERATED.resolve("blockstates/" + name + ".json")).getAsJsonObject("variants");
            JsonObject select = read(GENERATED.resolve("items/" + name + ".json")).getAsJsonObject("model");
            assertEquals("minecraft:block_state tier", select.get("property").getAsString() + " " + select.get("block_state_property").getAsString());
            for (SearedLook look : SearedTier.lookProperty(((BlockItem) item.get()).getBlock().defaultBlockState()).getPossibleValues()) {
                String suffix = look.art().equals("standard") ? "" : "_" + look.art();
                List<String> keys = variants.keySet().stream()
                        .filter(key -> List.of(key.split(",")).contains("tier=" + look.getSerializedName())).toList();
                assertTrue(!keys.isEmpty(), name + " has no variant for " + look);
                for (String key : keys) {
                    JsonElement variant = variants.get(key);
                    for (JsonElement entry : variant.isJsonArray() ? variant.getAsJsonArray() : List.of(variant)) {
                        String model = entry.getAsJsonObject().get("model").getAsString();
                        assertTrue(model.endsWith(suffix), key + " of " + name + " shows " + model);
                        textures.addAll(textures(model));
                    }
                }
                if (look.kept() && !suffix.isEmpty()) {
                    long shown = select.getAsJsonArray("cases").asList().stream().map(JsonElement::getAsJsonObject)
                            .filter(entry -> entry.get("when").getAsString().equals(look.getSerializedName())
                                    && entry.getAsJsonObject("model").get("model").getAsString().endsWith(suffix)).count();
                    assertEquals(1, shown, "item model of " + name + " for " + look);
                }
            }
        }
        for (String texture : textures) {
            assertTrue(Files.isRegularFile(ASSETS.resolve("textures/" + texture.replace("forgeweave:", "") + ".png")), "missing " + texture);
        }
    }

    private static List<String> textures(String model) throws IOException {
        String path = "models/" + model.replace("forgeweave:", "") + ".json";
        Path generated = GENERATED.resolve(path);
        JsonObject slots = read(Files.exists(generated) ? generated : ASSETS.resolve(path)).getAsJsonObject("textures");
        return slots.asMap().values().stream().map(JsonElement::getAsString).filter(texture -> !texture.startsWith("#")).toList();
    }

    @Test
    void everyLookHasANameAndARecipe() throws IOException {
        JsonObject lang = read(GENERATED.resolve("lang/en_us.json"));
        for (var item : items()) {
            assertTrue(lang.has(item.get().getDescriptionId()), "no text for " + item.get().getDescriptionId());
        }
        for (SearedLook look : SearedLook.KEPT) {
            assertTrue(lang.get("item.forgeweave.seared_look." + look.art()).getAsString().contains("%s"), "name of " + look);
            JsonObject recipe = read(ROOT.resolve("src/generated/resources/data/forgeweave/recipe/seared_look_" + look.art() + ".json"));
            assertEquals(look.getSerializedName(), recipe.get("look").getAsString());
        }
        JsonObject off = read(ROOT.resolve("src/generated/resources/data/forgeweave/recipe/seared_look_off.json"));
        assertTrue(!off.has("look"), "the recipe that takes a look off names none");
    }
}
