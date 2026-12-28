package dev.gkissel.forgeweave.compat.avaritia;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Two mods are called {@code avaritia}, and they name the neutronium ingot differently: AvaritiaNeo has {@code
 * neutronium_ingot} and Re:Avaritia has {@code neutron_ingot}. Cosmic neutronium has to work with either one.
 * {@code scripts/compat/packs/avaritia.txt} runs the real Re:Avaritia.
 */
class AvaritiaMaterialsTest {
    private static final String DATA = "/data/forgeweave/forgeweave/";
    private static final String TAG = "forgeweave:ingots/cosmic_neutronium";
    private static final Set<String> INGOTS = new TreeSet<>(List.of("avaritia:neutronium_ingot", "avaritia:neutron_ingot"));
    private static final Pattern PARTNER_ID = Pattern.compile("\"(avaritia:[a-z_]+)\"");

    /** The material, its melting and every part cast load with either mod. */
    @ParameterizedTest
    @ValueSource(strings = {"material/cosmic_neutronium", "melting_recipe/cosmic_neutronium",
            "casting_recipe/pickaxe_head_cosmic_neutronium", "casting_recipe/clay_plating_helmet_cosmic_neutronium"})
    void eitherIngotOpensTheGate(String file) throws IOException {
        JsonObject gate = read(DATA + file).getAsJsonArray("neoforge:conditions").get(0).getAsJsonObject();
        assertEquals("neoforge:or", gate.get("type").getAsString());
        assertEquals(INGOTS, partnerIds(gate));
    }

    @Test
    void eitherIngotMeltsAndRepairs() throws IOException {
        JsonObject material = read(DATA + "material/cosmic_neutronium");
        assertTrue(material.get("repair_item").toString().contains(TAG));
        assertTrue(material.getAsJsonArray("crafting_items").get(0).toString().contains(TAG));
        assertTrue(read(DATA + "melting_recipe/cosmic_neutronium").get("input").toString().contains(TAG));

        JsonObject tag = read("/data/forgeweave/tags/item/ingots/cosmic_neutronium");
        assertEquals(INGOTS, partnerIds(tag));
        for (JsonElement value : tag.getAsJsonArray("values")) {
            assertFalse(value.getAsJsonObject().get("required").getAsBoolean(), "the tag breaks without its mod");
        }
    }

    /** Each cast row waits for the ingot it pours, so only the installed mod's ingot comes out. */
    @ParameterizedTest
    @ValueSource(strings = {"ingot", "clay_ingot"})
    void theCastPoursTheInstalledModsIngot(String cast) throws IOException {
        Set<String> poured = new TreeSet<>();
        for (String suffix : List.of("", "_avaritia")) {
            JsonObject row = read(DATA + "casting_recipe/" + cast + "_cosmic_neutronium" + suffix);
            String result = row.getAsJsonObject("result").get("id").getAsString();
            assertEquals(Set.of(result), partnerIds(row.get("neoforge:conditions")));
            poured.add(result);
        }
        assertEquals(INGOTS, poured);
    }

    private static Set<String> partnerIds(JsonElement json) {
        Set<String> ids = new TreeSet<>();
        Matcher matcher = PARTNER_ID.matcher(json.toString());
        while (matcher.find()) {
            ids.add(matcher.group(1));
        }
        return ids;
    }

    private static JsonObject read(String path) throws IOException {
        try (InputStream stream = AvaritiaMaterialsTest.class.getResourceAsStream(path + ".json")) {
            return JsonParser.parseString(new String(stream.readAllBytes(), StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }
}
