package dev.gkissel.forgeweave.data;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The generated advancement tree under every combination of the toggles its steps are gated on.
 * Vanilla drops a step whose parent did not load, and a pack may switch off any set of features, so
 * one wrong gate silently cuts off everything after it. {@code AdvancementPathGameTests} loads the
 * same files through the real pack and config for the default, for classic and for each toggle.
 */
class AdvancementTreeTest {

    private static final Path GENERATED = LocalizationAuditTest.projectRoot().resolve("src/generated/resources");
    private static final String STEPS = "data/forgeweave/advancement";

    /** One generated file: its parent (null for the root), its gates and the lang keys it shows. */
    private record Step(String parent, Set<String> needs, List<String> langKeys) {}

    /** The steps of one overlay directory, on only while {@code offToggle} is off. */
    private record Overlay(String offToggle, Map<String, Step> steps) {}

    private static final Map<String, Step> BASE = read(GENERATED.resolve(STEPS));
    private static final List<Overlay> OVERLAYS = overlays();

    @Test
    void everyCombinationOfTogglesLeavesOneWholeTree() {
        List<String> toggles = new ArrayList<>(new TreeSet<>(Stream.concat(
                BASE.values().stream().flatMap(step -> step.needs().stream()),
                OVERLAYS.stream().map(Overlay::offToggle)).toList()));
        assertTrue(toggles.size() >= 9, "expected the tree to be gated on the content toggles, got " + toggles);
        for (int bits = 0; bits < 1 << toggles.size(); bits++) {
            Set<String> off = new TreeSet<>();
            for (int toggle = 0; toggle < toggles.size(); toggle++) {
                if ((bits & 1 << toggle) != 0) {
                    off.add(toggles.get(toggle));
                }
            }
            Map<String, Step> loaded = loadedWith(off);
            Set<String> roots = new TreeSet<>();
            loaded.forEach((id, step) -> {
                if (step.parent() == null) {
                    roots.add(id);
                } else {
                    assertTrue(loaded.containsKey(step.parent()),
                            id + " loads without its parent " + step.parent() + " when these are off: " + off);
                }
            });
            assertEquals(Set.of("root"), roots, "roots when these are off: " + off);
        }
    }

    /** Every parent chain ends at the root, so there is no loop vanilla would throw away. */
    @Test
    void everyStepLeadsBackToTheGuideBook() {
        Map<String, Step> loaded = loadedWith(Set.of());
        assertEquals(54, loaded.size(), "steps with everything on");
        for (String id : loaded.keySet()) {
            Set<String> seen = new HashSet<>();
            for (String at = id; at != null; at = loaded.get(at).parent()) {
                assertTrue(seen.add(at), id + " hangs from a loop through " + at);
            }
        }
    }

    /** A step moved to another parent by an overlay is the same step, or its progress would not carry over. */
    @Test
    void anOverlayOnlyMovesStepsThatExist() {
        for (Overlay overlay : OVERLAYS) {
            overlay.steps().forEach((id, step) -> {
                assertTrue(BASE.containsKey(id), overlay.offToggle() + " adds an unknown step " + id);
                assertEquals(BASE.get(id).langKeys(), step.langKeys(), id + " reads differently without " + overlay.offToggle());
            });
        }
    }

    @Test
    void everyStepIsNamedInEveryLanguage() throws IOException {
        Path translations = LocalizationAuditTest.projectRoot().resolve("src/main/resources/assets/forgeweave/lang");
        for (Path lang : List.of(GENERATED.resolve("assets/forgeweave/lang/en_us.json"),
                translations.resolve("zh_cn.json"), translations.resolve("pt_br.json"))) {
            JsonObject strings = JsonParser.parseString(Files.readString(lang)).getAsJsonObject();
            BASE.forEach((id, step) -> step.langKeys().forEach(key ->
                    assertTrue(strings.has(key), lang.getFileName() + " has no " + key + " for " + id)));
        }
    }

    private static Map<String, Step> loadedWith(Set<String> off) {
        Map<String, Step> files = new TreeMap<>(BASE);
        OVERLAYS.stream().filter(overlay -> off.contains(overlay.offToggle())).forEach(overlay -> files.putAll(overlay.steps()));
        files.values().removeIf(step -> step.needs().stream().anyMatch(off::contains));
        return files;
    }

    /** In the order {@code pack.mcmeta} lists them: a later overlay's file wins over an earlier one's. */
    private static List<Overlay> overlays() {
        List<Overlay> overlays = new ArrayList<>();
        JsonObject meta = json(GENERATED.resolve("pack.mcmeta"));
        for (JsonElement entry : meta.getAsJsonObject("neoforge:overlays").getAsJsonArray("entries")) {
            JsonArray conditions = entry.getAsJsonObject().getAsJsonArray("neoforge:conditions");
            assertEquals(1, conditions.size());
            JsonObject not = conditions.get(0).getAsJsonObject();
            assertEquals("neoforge:not", not.get("type").getAsString());
            overlays.add(new Overlay(toggle(not.getAsJsonObject("value")),
                    read(GENERATED.resolve(entry.getAsJsonObject().get("directory").getAsString()).resolve(STEPS))));
        }
        return overlays;
    }

    private static Map<String, Step> read(Path directory) {
        Map<String, Step> steps = new HashMap<>();
        try (Stream<Path> files = Files.walk(directory)) {
            for (Path file : files.filter(path -> path.toString().endsWith(".json")).toList()) {
                String id = directory.relativize(file).toString().replace('\\', '/').replace(".json", "");
                if (id.startsWith("recipes/")) {
                    continue;
                }
                JsonObject json = json(file);
                Set<String> needs = new TreeSet<>();
                if (json.has("neoforge:conditions")) {
                    json.getAsJsonArray("neoforge:conditions").forEach(condition -> needs.add(toggle(condition.getAsJsonObject())));
                }
                JsonObject display = json.getAsJsonObject("display");
                steps.put(id, new Step(json.has("parent") ? json.get("parent").getAsString().replace("forgeweave:", "") : null,
                        needs, Stream.of("title", "description")
                                .map(key -> display.getAsJsonObject(key).get("translate").getAsString()).toList()));
            }
        } catch (IOException failure) {
            throw new UncheckedIOException(failure);
        }
        return steps;
    }

    private static String toggle(JsonObject condition) {
        assertEquals("forgeweave:compat_toggle", condition.get("type").getAsString());
        return condition.get("toggle").getAsString();
    }

    private static JsonObject json(Path file) {
        try {
            return JsonParser.parseString(Files.readString(file)).getAsJsonObject();
        } catch (IOException failure) {
            throw new UncheckedIOException(failure);
        }
    }
}
