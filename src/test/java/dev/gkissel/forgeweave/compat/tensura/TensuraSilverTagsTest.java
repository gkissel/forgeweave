package dev.gkissel.forgeweave.compat.tensura;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** The silver of Tensura: Reincarnated, in the tags our silver rows read. No test server has the mod. */
class TensuraSilverTagsTest {

    @ParameterizedTest
    @CsvSource({"ingots/silver,tensura:silver_ingot", "nuggets/silver,tensura:silver_nugget",
            "storage_blocks/silver,tensura:silver_block", "raw_materials/silver,tensura:raw_silver",
            "storage_blocks/raw_silver,tensura:raw_silver_block",
            "ores/silver,tensura:silver_ore tensura:deepslate_silver_ore"})
    void theSilverIsInTheTagAndOptional(String tag, String items) throws IOException {
        List<String> found = new ArrayList<>();
        for (JsonElement value : read("/data/c/tags/item/" + tag + ".json").getAsJsonArray("values")) {
            JsonObject entry = value.getAsJsonObject();
            assertFalse(entry.get("required").getAsBoolean(), tag + " breaks without the mod");
            found.add(entry.get("id").getAsString());
        }
        assertEquals(List.of(items.split(" ")), found);
    }

    private static JsonObject read(String path) throws IOException {
        try (InputStream in = TensuraSilverTagsTest.class.getResourceAsStream(path)) {
            assertNotNull(in, path + " does not ship");
            return JsonParser.parseString(new String(in.readAllBytes(), StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }
}
