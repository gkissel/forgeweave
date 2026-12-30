package dev.gkissel.forgeweave.material;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;

import net.minecraft.SharedConstants;
import net.minecraft.core.HolderLookup;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import dev.gkissel.forgeweave.item.PartItem;

/**
 * The {@code handle} trait list, and a check that no material file names a list {@link Material.Traits}
 * does not read. Traits under such a key never reach a tool.
 */
class HandleTraitScopeTest {

    private static HolderLookup.Provider registries;

    @BeforeAll
    static void loadShippedMaterials() throws IOException {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        registries = ShippedMaterials.registries();
    }

    private static Path projectRoot() {
        for (Path dir = Path.of("").toAbsolutePath(); dir != null; dir = dir.getParent()) {
            if (Files.exists(dir.resolve("settings.gradle"))) {
                return dir;
            }
        }
        throw new AssertionError("could not locate the project root");
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath("forgeweave", path);
    }

    private static Material.Traits traits(String json) {
        return Material.Traits.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(json)).getOrThrow();
    }

    private static List<String> unreadKeys(JsonObject traits) {
        return Material.Traits.unreadKeys(JsonOps.INSTANCE, JsonOps.INSTANCE.getMap(traits).getOrThrow());
    }

    @Test
    void murkironGivesItsDuskTraitsOnTheHandleOnly() {
        Material.Traits murkiron = registries.lookupOrThrow(Material.REGISTRY)
                .getOrThrow(ResourceKey.create(Material.REGISTRY, id("murkiron"))).value().traits();
        assertEquals(List.of(id("blighted"), id("duskgrasp"), id("dusksnare")), murkiron.forPart(PartItem.Kind.HANDLE));
        assertEquals(List.of(id("harrying")), murkiron.forPart(PartItem.Kind.HEAD));
        for (PartItem.Kind kind : List.of(PartItem.Kind.EXTRA, PartItem.Kind.BOW, PartItem.Kind.PROJECTILE)) {
            assertEquals(List.of(id("blighted")), murkiron.forPart(kind), kind.name());
        }
        for (PartItem.Kind kind : List.of(PartItem.Kind.PLATING, PartItem.Kind.MAILLE)) {
            assertEquals(List.of(id("blightward")), murkiron.forPart(kind), kind.name());
        }
        assertTrue(murkiron.all().containsAll(List.of(id("duskgrasp"), id("dusksnare"))));
    }

    @Test
    void theListSurvivesTheTripToAClientAndAnAbsentOneIsNotWritten() {
        Material.Traits with = traits("{ \"general\": [\"forgeweave:heft\"], \"handle\": [\"forgeweave:duskgrasp\"] }");
        JsonElement written = Material.Traits.CODEC.encodeStart(JsonOps.INSTANCE, with).getOrThrow();
        assertEquals(with, Material.Traits.CODEC.parse(JsonOps.INSTANCE, written).getOrThrow());

        Material.Traits without = traits("{ \"general\": [\"forgeweave:heft\"], \"head\": [\"forgeweave:jagged\"] }");
        assertEquals(List.of(id("heft")), without.forPart(PartItem.Kind.HANDLE));
        assertFalse(Material.Traits.CODEC.encodeStart(JsonOps.INSTANCE, without).getOrThrow().getAsJsonObject().has("handle"));
    }

    /** A pack with a misspelt list still loads. It gets a warning in the log, which names the key. */
    @Test
    void anUnknownListIsReportedAndTheRestStillLoads() {
        String json = "{ \"general\": [\"forgeweave:heft\"], \"handel\": [\"forgeweave:duskgrasp\"] }";
        assertEquals(List.of("handel"), unreadKeys(JsonParser.parseString(json).getAsJsonObject()));
        assertEquals(List.of(id("heft")), traits(json).all());
    }

    @Test
    void noMaterialFileNamesAListNothingReads() throws IOException {
        Path root = projectRoot();
        List<String> unread = new ArrayList<>();
        int checked = 0;
        try (Stream<Path> walk = Files.walk(root.resolve("src"))) {
            for (Path file : walk.filter(path -> path.toString().replace('\\', '/').matches(".*/data/[^/]+/forgeweave/material/.*\\.json"))
                    .toList()) {
                JsonObject material = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
                if (material.has("traits")) {
                    checked++;
                    unreadKeys(material.getAsJsonObject("traits"))
                            .forEach(key -> unread.add(root.relativize(file) + " has traits." + key));
                }
            }
        }
        assertTrue(checked > 200, "expected the whole roster, checked " + checked);
        assertEquals(List.of(), unread, "Material.Traits does not read these lists, so their traits never reach a "
                + "tool. Use one of " + Material.Traits.KEYS + ", or teach Material.Traits the new one");
    }
}
