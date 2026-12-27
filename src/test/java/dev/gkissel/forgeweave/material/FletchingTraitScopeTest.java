package dev.gkissel.forgeweave.material;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;

import net.minecraft.SharedConstants;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import dev.gkissel.forgeweave.item.PartItem;

/**
 * The optional {@code fletching} trait list (issue #1485) and the four materials that came with it:
 * leather, bamboo, phantom membrane and wool. {@code SoftMaterialGameTests} covers what they do in play.
 */
class FletchingTraitScopeTest {

    private static RegistryOps<JsonElement> ops;

    @BeforeAll
    static void bootstrapMinecraft() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        ops = RegistryOps.create(JsonOps.INSTANCE, RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY));
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath("forgeweave", path);
    }

    private static Path projectRoot() {
        for (Path dir = Path.of("").toAbsolutePath(); dir != null; dir = dir.getParent()) {
            if (Files.exists(dir.resolve("settings.gradle"))) {
                return dir;
            }
        }
        throw new AssertionError("could not locate the project root");
    }

    private static JsonObject read(Path file) throws IOException {
        return JsonParser.parseString(Files.readString(file)).getAsJsonObject();
    }

    private static Material shipped(String name) throws IOException {
        return Material.CODEC.parse(ops, read(projectRoot()
                .resolve("src/main/resources/data/forgeweave/forgeweave/material/" + name + ".json"))).getOrThrow();
    }

    /** A pack or add-on file from before the field, with {@code traits} as given. */
    private static Material old(String traits) {
        return Material.CODEC.parse(ops, JsonParser.parseString("""
                {
                  "fletching": { "accuracy": 0.8, "modifier": 1.2 },
                  "incorrect_for_tool": "minecraft:incorrect_for_stone_tool",
                  %s,
                  "crafting_items": [ { "ingredient": { "item": "minecraft:feather" }, "value": 144 } ],
                  "repair_item": { "item": "minecraft:feather" },
                  "color": "#FFFFFF"
                }
                """.formatted(traits))).getOrThrow();
    }

    /** Both older shapes still load, and their fletching keeps the general trait it always gave. */
    @Test
    void aFileWithoutTheListLoadsAndFallsBackToGeneral() {
        for (String traits : List.of("\"trait\": \"forgeweave:hovering\"",
                "\"traits\": { \"general\": [\"forgeweave:hovering\"], \"head\": [\"forgeweave:jagged\"] }")) {
            Material material = old(traits);
            assertEquals(List.of(), material.traits().fletching());
            assertEquals(List.of(id("hovering")), material.traits().forPart(PartItem.Kind.FLETCHING));
        }
    }

    /** No material that ships without the list may gain it on the way to a client, or lose anything else. */
    @Test
    void anAbsentListIsNotWritten() throws IOException {
        int without = 0;
        for (Path folder : List.of(projectRoot().resolve("src/main/resources/data/forgeweave/forgeweave/material"),
                projectRoot().resolve("src/gametest/resources/data/gametest_addon/forgeweave/material"))) {
            try (Stream<Path> files = Files.list(folder)) {
                for (Path file : files.filter(path -> path.toString().endsWith(".json")).toList()) {
                    Material material = Material.CODEC.parse(ops, read(file)).getOrThrow();
                    JsonObject traits = Material.CODEC.encodeStart(ops, material).getOrThrow()
                            .getAsJsonObject().getAsJsonObject("traits");
                    assertEquals(material.traits(), Material.Traits.CODEC.parse(ops, traits).getOrThrow(), file.toString());
                    if (material.traits().fletching().isEmpty()) {
                        assertFalse(traits.has("fletching"), file + " has no fletching list to write");
                        without++;
                    }
                }
            }
        }
        assertTrue(without > 200, "expected the whole roster, walked " + without);
    }

    @Test
    void theListReplacesGeneralOnAFletchingOnly() {
        Material.Traits traits = old("\"traits\": { \"general\": [\"forgeweave:heft\"], \"fletching\": [\"forgeweave:leafsprung\"] }")
                .traits();
        for (PartItem.Kind kind : PartItem.Kind.values()) {
            assertEquals(List.of(id(kind == PartItem.Kind.FLETCHING ? "leafsprung" : "heft")), traits.forPart(kind),
                    kind.name());
        }
        assertEquals(List.of(id("heft"), id("leafsprung")), traits.all());
    }

    /** {@code -} where a material doesn't make that part. */
    @ParameterizedTest
    @CsvSource({
            // material, handle, extra, bowstring, shaft, fletching, bow
            "leather,          1.0/20, 30, 1.2, -,     -,        -",
            "bamboo,           1.1/15, 10, -,   1.1/8, -,        1.2/0.9/0.0",
            "phantom_membrane, -,      20, 1.1, -,     0.9/1.25, -",
            "wool,             -,      10, 0.8, -,     0.7/1.3,  -"
    })
    void theFourCarryTheirApprovedNumbers(String name, String handle, String extra, String bowstring, String shaft,
            String fletching, String bow) throws IOException {
        Material material = shipped(name);
        assertEquals(handle, material.handle().map(h -> h.durabilityModifier() + "/" + h.durability()).orElse("-"));
        assertEquals(extra, material.extraDurability().map(String::valueOf).orElse("-"));
        assertEquals(bowstring, material.bowstring().map(b -> String.valueOf(b.modifier())).orElse("-"));
        assertEquals(shaft, material.shaft().map(s -> s.modifier() + "/" + s.bonusAmmo()).orElse("-"));
        assertEquals(fletching, material.fletching().map(f -> f.accuracy() + "/" + f.modifier()).orElse("-"));
        assertEquals(bow, material.bow().map(b -> b.drawspeed() + "/" + b.range() + "/" + b.bonusDamage()).orElse("-"));
        assertFalse(material.castOnly(), name + " is made at the Part Builder");
    }

    @Test
    void onlyBambooMakesHeadsAndOnlyLeatherMakesPlating() throws IOException {
        assertEquals(new Material.Head(45, 2.2F, 1.5F), shipped("bamboo").head().orElseThrow());
        Material.Plating plating = shipped("leather").plating().orElseThrow();
        assertEquals(List.of(1.0F, 3.0F, 2.0F, 1.0F), Stream.of(plating.helmet(), plating.chestplate(),
                plating.leggings(), plating.boots()).map(Material.PlatingPiece::armor).toList());
        assertEquals(List.of(55, 80, 75, 65), Stream.of(plating.helmet(), plating.chestplate(),
                plating.leggings(), plating.boots()).map(Material.PlatingPiece::durability).toList());
        for (String name : List.of("leather", "phantom_membrane", "wool")) {
            assertTrue(shipped(name).head().isEmpty(), name);
            assertTrue(shipped(name).maille(), name);
        }
        for (String name : List.of("bamboo", "phantom_membrane", "wool")) {
            assertTrue(shipped(name).plating().isEmpty(), name);
        }
        assertFalse(shipped("bamboo").maille());
    }

    @ParameterizedTest
    @CsvSource({ "leather, heft, bracingplate, heft", "bamboo, ecological, ecological, ecological",
            "phantom_membrane, duskmend, skyfall, featherglide", "wool, heft, heft, leafsprung" })
    void theFourGiveTheirApprovedTraits(String name, String general, String maille, String fletching) throws IOException {
        Material.Traits traits = shipped(name).traits();
        assertEquals(List.of(id(general)), traits.forPart(PartItem.Kind.EXTRA));
        assertEquals(List.of(id(general)), traits.forPart(PartItem.Kind.BOWSTRING));
        assertEquals(List.of(id(maille)), traits.forPart(PartItem.Kind.MAILLE));
        assertEquals(List.of(id(fletching)), traits.forPart(PartItem.Kind.FLETCHING));
    }
}
