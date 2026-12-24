package dev.gkissel.forgeweave.data;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import org.junit.jupiter.api.Test;

/**
 * Issue #1350: a fluid some solid melts into needs a casting row that makes a plain solid again, or
 * the player can only alloy it or carry it off in a bucket. Walks the shipped files, so a row gated on
 * a mod that is not installed here counts too. {@code CastBackGameTests} checks the amounts.
 */
class CastBackCoverageTest {
    private static final Path DATA = LocalizationAuditTest.projectRoot()
            .resolve("src/main/resources/data/forgeweave/forgeweave");

    /** Fluids that stay fluid, and why. */
    private static final Map<String, String> NO_WAY_BACK = Map.of(
            "minecraft:water", "ice and snow come from cold, not from a cast");

    @Test
    void everyFluidASolidMeltsIntoCastsIntoASolid() throws IOException {
        Set<String> melted = new TreeSet<>();
        for (JsonObject melt : rows("melting_recipe")) {
            melted.add(melt.get("fluid").getAsString());
            if (melt.has("byproduct")) {
                melted.add(melt.getAsJsonObject("byproduct").get("fluid").getAsString());
            }
        }
        Set<String> cast = new TreeSet<>();
        for (JsonObject row : rows("casting_recipe")) {
            if (row.has("fluid") && makesAPlainSolid(row)) {
                cast.add(row.get("fluid").getAsString());
            }
        }
        assertTrue(melted.size() > 100, "expected the whole melting roster, found " + melted.size());

        Set<String> stuck = new TreeSet<>(melted);
        stuck.removeAll(cast);
        assertEquals(new TreeSet<>(NO_WAY_BACK.keySet()), stuck,
                "a fluid with no casting row needs one, or a reason in NO_WAY_BACK; one that has a row must leave the list");
    }

    /** Not a tool part, not a new cast, and not poured over some other item that is worth something itself. */
    private static boolean makesAPlainSolid(JsonObject row) {
        JsonObject result = row.getAsJsonObject("result");
        if (result.has("components") || result.has("id") && isCast(result.get("id").getAsString())) {
            return false;
        }
        if (!row.has("cast")) {
            return true;
        }
        // 26.1 writes an ingredient as a plain id, or "#id" for a tag, which neither check below matches.
        if (!row.get("cast").isJsonPrimitive()) {
            return false;
        }
        String held = row.get("cast").getAsString();
        return isCast(held) || held.equals("minecraft:glass_bottle");
    }

    private static boolean isCast(String item) {
        return item.startsWith("forgeweave:cast_") || item.startsWith("forgeweave:clay_cast_");
    }

    private static List<JsonObject> rows(String registry) throws IOException {
        try (var files = Files.walk(DATA.resolve(registry))) {
            return files.filter(path -> path.toString().endsWith(".json")).map(CastBackCoverageTest::read).toList();
        }
    }

    private static JsonObject read(Path path) {
        try {
            return JsonParser.parseString(Files.readString(path)).getAsJsonObject();
        } catch (IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }
}
