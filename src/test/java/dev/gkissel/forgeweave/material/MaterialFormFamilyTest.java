package dev.gkissel.forgeweave.material;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Stream;

import com.electronwill.nightconfig.core.UnmodifiableConfig;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import org.junit.jupiter.api.Test;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;

import net.neoforged.neoforge.common.ModConfigSpec;

import dev.gkissel.forgeweave.config.ForgeweaveStartupConfig;

/**
 * Issue #1370: every material form item sits under exactly one toggle, and no shipped file breaks when
 * that toggle takes the item away. The second half reads the JSON itself, because with every toggle on
 * (the only state a unit test or GameTest runs in) an ungated row loads fine.
 */
class MaterialFormFamilyTest {

    private static final Path ROOT = projectRoot();

    private static Path projectRoot() {
        for (Path dir = Path.of("").toAbsolutePath(); dir != null; dir = dir.getParent()) {
            if (Files.exists(dir.resolve("settings.gradle"))) {
                return dir;
            }
        }
        throw new AssertionError("could not locate project root");
    }

    /** Item id to the families that claim it. */
    private static Map<String, List<MaterialFormFamily>> claims() {
        Map<String, List<MaterialFormFamily>> claims = new TreeMap<>();
        for (MaterialFormFamily family : MaterialFormFamily.values()) {
            for (MaterialForms.FormedMaterial material : MaterialForms.ALL) {
                for (MaterialForm form : family.forms()) {
                    if (material.forms().contains(form)) {
                        claims.computeIfAbsent("forgeweave:" + form.itemId(material.id()), id -> new ArrayList<>()).add(family);
                    }
                }
            }
        }
        return claims;
    }

    @Test
    void theFamiliesCoverTheseForms() {
        Map<MaterialFormFamily, List<MaterialForm>> expected = new EnumMap<>(Map.of(
                MaterialFormFamily.DUSTS, List.of(MaterialForm.DUST),
                MaterialFormFamily.SMALL_DUSTS, List.of(MaterialForm.SMALL_DUST, MaterialForm.TINY_DUST),
                MaterialFormFamily.PLATES, List.of(MaterialForm.PLATE, MaterialForm.DOUBLE_PLATE),
                MaterialFormFamily.RODS, List.of(MaterialForm.ROD),
                MaterialFormFamily.GEARS, List.of(MaterialForm.GEAR),
                MaterialFormFamily.WIRES, List.of(MaterialForm.WIRE),
                MaterialFormFamily.ORE_PROCESSING, List.of(MaterialForm.CLUMP, MaterialForm.DIRTY_DUST, MaterialForm.SHARD)));
        Map<MaterialFormFamily, List<MaterialForm>> actual = new EnumMap<>(MaterialFormFamily.class);
        for (MaterialFormFamily family : MaterialFormFamily.values()) {
            actual.put(family, family.forms());
        }
        assertEquals(expected, actual);
    }

    @Test
    void everyFormItemBelongsToExactlyOneFamilyAndIsRegisteredByDefault() {
        Map<String, List<MaterialFormFamily>> claims = claims();
        assertEquals(407, claims.size());
        assertEquals(List.of(), claims.entrySet().stream().filter(claim -> claim.getValue().size() != 1).toList());
        assertEquals(List.of(), claims.keySet().stream()
                .filter(id -> !BuiltInRegistries.ITEM.containsKey(Identifier.parse(id))).toList());
    }

    @Test
    void theStartupFileHasOneToggleThatDefaultsOnPerFamily() {
        UnmodifiableConfig section = ForgeweaveStartupConfig.SPEC.getSpec().get("materialForms");
        assertEquals(Stream.of(MaterialFormFamily.values()).map(MaterialFormFamily::configKey).toList(),
                section.entrySet().stream().map(entry -> entry.getKey()).toList());
        section.entrySet().forEach(entry -> assertEquals(true,
                ((ModConfigSpec.ValueSpec) entry.getRawValue()).getDefault(), entry.getKey()));
    }

    /**
     * Recipes and advancements that name a form item need {@code neoforge:registered} on it, and smeltery
     * rows {@code forgeweave:item_registered}. Tags need it optional. A row reading a tag only the forms
     * fill needs a condition on that tag, or vanilla puts an "Empty Tag" barrier in its ingredient.
     */
    @Test
    void everyShippedFileThatNamesAFormSurvivesWithoutIt() throws IOException {
        Set<String> items = claims().keySet();
        Set<String> tags = new HashSet<>();
        for (MaterialForm form : MaterialForm.values()) {
            tags.add("c:" + form.tagFamily());
            MaterialForms.ALL.stream().filter(material -> material.forms().contains(form))
                    .forEach(material -> tags.add("c:" + form.tagPath(material.id())));
        }
        List<String> problems = new ArrayList<>();
        int gated = 0;
        int optional = 0;
        for (Path file : jsonFiles()) {
            JsonObject root = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8)).getAsJsonObject();
            if (file.toString().contains("/tags/")) {
                for (JsonElement value : root.getAsJsonArray("values")) {
                    if (value.isJsonObject() && items.contains(value.getAsJsonObject().get("id").getAsString())) {
                        optional++;
                        if (value.getAsJsonObject().get("required").getAsBoolean()) {
                            problems.add(file + ": " + value + " is required");
                        }
                    } else if (value.isJsonPrimitive() && items.contains(value.getAsString())) {
                        problems.add(file + ": " + value + " is required");
                    }
                }
                continue;
            }
            Set<String> gates = new HashSet<>();
            JsonArray conditions = root.getAsJsonArray("neoforge:conditions");
            if (conditions != null) {
                conditions.forEach(condition -> addGate(condition.getAsJsonObject(), gates));
            }
            root.remove("neoforge:conditions");
            Set<String> named = new HashSet<>();
            collectStrings(root, named);
            for (String name : named) {
                String id = name.startsWith("#") ? name.substring(1) : name;
                if (items.contains(id) || tags.contains(id)) {
                    gated++;
                    if (!gates.contains(id)) {
                        problems.add(file + ": nothing gates " + id);
                    }
                }
            }
        }
        assertTrue(optional == 407 && gated > 1000, "non-vacuity: saw " + optional + " tag entries and " + gated + " gated names");
        assertEquals(List.of(), problems);
    }

    /** Top-level conditions only: a gate inside an {@code or} would not hold on its own. */
    private static void addGate(JsonObject condition, Set<String> gates) {
        switch (condition.get("type").getAsString()) {
            case "forgeweave:item_registered" -> gates.add(condition.get("value").getAsString());
            case "neoforge:registered" -> {
                if (!condition.has("registry") || condition.get("registry").getAsString().equals("minecraft:item")) {
                    gates.add(condition.get("value").getAsString());
                }
            }
            case "forgeweave:common_tag_filled" -> condition.getAsJsonArray("tags").forEach(tag -> gates.add(tag.getAsString()));
            case "neoforge:not" -> {
                JsonObject value = condition.getAsJsonObject("value");
                if (value.get("type").getAsString().equals("neoforge:tag_empty")) {
                    gates.add(value.get("tag").getAsString());
                }
            }
            default -> { }
        }
    }

    private static void collectStrings(JsonElement element, Set<String> out) {
        if (element.isJsonObject()) {
            element.getAsJsonObject().asMap().values().forEach(value -> collectStrings(value, out));
        } else if (element.isJsonArray()) {
            element.getAsJsonArray().forEach(value -> collectStrings(value, out));
        } else if (element.isJsonPrimitive()) {
            out.add(element.getAsString());
        }
    }

    private static List<Path> jsonFiles() throws IOException {
        List<Path> files = new ArrayList<>();
        for (String dir : List.of("src/main/resources/data", "src/main/resources/datapacks", "src/generated/resources/data")) {
            try (Stream<Path> walk = Files.walk(ROOT.resolve(dir))) {
                walk.filter(path -> path.toString().endsWith(".json")).forEach(files::add);
            }
        }
        return files;
    }
}
