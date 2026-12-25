package dev.gkissel.forgeweave.data;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.stream.Stream;

import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import org.junit.jupiter.api.Test;

/**
 * All the parts of one material are cast under the same {@code neoforge:conditions}, as
 * {@code scripts/generate_compat_smeltery.py} writes them. A part whose rows were copied by hand from
 * an older gate cannot be cast where every other part of that material can.
 */
class PartCastGateTest {

    @Test
    void everyPartOfAMaterialIsCastUnderTheSameConditions() throws IOException {
        Path castings = LocalizationAuditTest.projectRoot()
                .resolve("src/main/resources/data/forgeweave/forgeweave/casting_recipe");
        Map<String, Map<JsonElement, List<String>>> gates = new HashMap<>();
        try (Stream<Path> files = Files.list(castings)) {
            for (Path file : files.sorted().toList()) {
                JsonObject recipe = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8)).getAsJsonObject();
                JsonObject components = recipe.getAsJsonObject("result").getAsJsonObject("components");
                if (components == null || !components.has("forgeweave:material")) {
                    continue;
                }
                JsonElement gate = recipe.has("neoforge:conditions") ? recipe.get("neoforge:conditions") : JsonNull.INSTANCE;
                gates.computeIfAbsent(components.get("forgeweave:material").getAsString(), material -> new HashMap<>())
                        .merge(gate, List.of(file.getFileName().toString()),
                                (a, b) -> Stream.concat(a.stream(), b.stream()).toList());
            }
        }
        assertTrue(gates.size() > 100, "expected part casts for more than " + gates.size() + " materials");

        TreeSet<String> split = new TreeSet<>();
        gates.forEach((material, byGate) -> {
            if (byGate.size() > 1) {
                split.add(material + ": " + byGate.values().stream().filter(files -> files.size() < 10).toList());
            }
        });
        assertEquals(new TreeSet<String>(), split, "materials whose parts are cast under different conditions");
    }
}
