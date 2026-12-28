package dev.gkissel.forgeweave.fabric.data;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import org.junit.jupiter.api.Test;

/** Fabric adds the loot tables that the NeoForge build's loot modifier files add. */
class ForgeweaveFabricLootTest {
    @Test
    void addsWhatTheLootModifierFilesAdd() throws IOException {
        Map<String, String> files = new TreeMap<>();
        try (Stream<Path> modifiers = Files.list(Path.of("../src/generated/resources/data/forgeweave/loot_modifiers"))) {
            for (Path file : modifiers.toList()) {
                JsonObject modifier = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
                assertEquals("neoforge:add_table", modifier.get("type").getAsString(), file.toString());
                JsonObject condition = modifier.getAsJsonArray("conditions").get(0).getAsJsonObject();
                assertEquals("neoforge:loot_table_id", condition.get("condition").getAsString(), file.toString());
                files.put(condition.get("loot_table_id").getAsString(), modifier.get("table").getAsString());
            }
        }
        assertEquals(files, new TreeMap<>(ForgeweaveFabricLoot.ADDED.entrySet().stream().collect(Collectors.toMap(
                added -> added.getKey().identifier().toString(), added -> added.getValue().identifier().toString()))));
    }
}
