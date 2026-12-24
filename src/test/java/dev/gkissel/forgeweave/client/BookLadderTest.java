package dev.gkissel.forgeweave.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Items;
import dev.gkissel.forgeweave.client.book.MiningLadder;

/**
 * Keeps the book's mining ladder diagram ({@code book/ladder/mining.json}) true to the data it
 * describes: the rungs climb the real tier ladder in order, every head listed under a rung is a
 * material on that rung, and every ore is a registered item.
 */
class BookLadderTest {

    private static final List<String> TIERS =
            List.of("wooden", "stone", "iron", "diamond", "netherite", "hardcinder", "warspar", "resonite");

    private static final MiningLadder LADDER = MiningLadder.load("ladder/mining.json");

    @Test
    void theRungsClimbTheWholeLadderInOrder() {
        assertEquals(TIERS, LADDER.rungs().stream().map(MiningLadder.Rung::tier).toList());
    }

    @Test
    void everyHeadSitsOnTheRungItIsListedUnder() throws IOException {
        for (MiningLadder.Rung rung : LADDER.rungs()) {
            assertFalse(rung.heads().isEmpty(), rung.tier() + " lists no head");
            for (var head : rung.heads()) {
                Path file = projectRoot().resolve(Path.of("src/main/resources/data", head.getNamespace(),
                        "forgeweave/material", head.getPath() + ".json"));
                String tag = JsonParser.parseString(Files.readString(file)).getAsJsonObject()
                        .get("incorrect_for_tool").getAsString();
                assertEquals("incorrect_for_" + rung.tier() + "_tool", tag.substring(tag.indexOf(':') + 1),
                        head + " is listed under " + rung.tier() + " but its material says " + tag);
            }
        }
    }

    @Test
    void everyOreIsARegisteredItem() {
        for (MiningLadder.Rung rung : LADDER.rungs()) {
            for (MiningLadder.Ore ore : rung.ores()) {
                assertNotEquals(Items.AIR, BuiltInRegistries.ITEM.getValue(ore.item()), ore.item() + " is not an item");
            }
        }
    }

    /** Issue #1353: a level is named after what it mines, as in 1.12, never after the tool that has it. */
    @Test
    void everyLevelIsNamedAfterWhatItMines() throws IOException {
        JsonObject lang = english();
        assertEquals("Mining Level", lang.get("tooltip.forgeweave.tool_tier").getAsString());
        assertEquals(List.of("Stone", "Iron", "Diamond", "Obsidian", "Cobalt", "Hardcinder", "Warspar", "Resonite"),
                TIERS.stream().map(tier -> levelName(lang, tier)).toList());
        for (MiningLadder.Rung rung : LADDER.rungs()) {
            String name = levelName(lang, rung.tier()).toLowerCase(Locale.ROOT);
            assertTrue(rung.ores().stream().anyMatch(ore -> ore.item().getPath().startsWith(name)),
                    "the " + name + " level opens nothing called " + name + ": " + rung.ores());
        }
    }

    /**
     * The sentence under each level answers "what does this mine, and what do I make next": it names
     * the level's first head, the thing the level is named after, and the first head of the level above.
     */
    @Test
    void everyLevelSaysWhatItMinesAndWhatComesNext() throws IOException {
        JsonObject lang = english();
        for (int i = 0; i < LADDER.rungs().size(); i++) {
            MiningLadder.Rung rung = LADDER.rungs().get(i);
            String note = lang.get(MiningLadder.NOTE + rung.tier()).getAsString().toLowerCase(Locale.ROOT);
            assertTrue(note.contains(rung.heads().get(0).getPath()), rung.tier() + " names no example head: " + note);
            assertTrue(note.contains("mines") && note.contains(levelName(lang, rung.tier()).toLowerCase(Locale.ROOT)),
                    rung.tier() + " does not say what it mines: " + note);
            if (i + 1 < LADDER.rungs().size()) {
                String next = LADDER.rungs().get(i + 1).heads().get(0).getPath();
                assertTrue(note.contains("next: ") && note.substring(note.indexOf("next: ")).contains(next),
                        rung.tier() + " does not lead to " + next + ": " + note);
            }
        }
    }

    /** The book's lists of levels and the capped modifiers use the same names as the tooltip. */
    @Test
    void theTextsThatListLevelsUseTheirNames() throws IOException {
        JsonObject lang = english();
        String names = String.join(", ", TIERS.stream().map(tier -> levelName(lang, tier)).toList());
        assertTrue(lang.get("book.forgeweave.intro.progression.text").getAsString().contains(names),
                "The Whole Ladder must list " + names);
        // ForgeweaveModifiers.DIAMOND_TIER_CAP, EMERALD_TIER_CAP and NETHERITE_TIER: rungs 3, 2 and 4.
        for (String key : List.of("description", "effect.2")) {
            assertNames(lang, "modifier.forgeweave.diamond." + key, levelName(lang, TIERS.get(3)));
        }
        for (String key : List.of("description", "effect.1")) {
            assertNames(lang, "modifier.forgeweave.emerald." + key, levelName(lang, TIERS.get(2)));
            assertNames(lang, "modifier.forgeweave.netherite." + key, levelName(lang, TIERS.get(4)));
        }
    }

    private static void assertNames(JsonObject lang, String key, String level) {
        String text = lang.get(key).getAsString();
        assertTrue(text.contains(level), key + " must name the " + level + " level: " + text);
    }

    private static String levelName(JsonObject lang, String tier) {
        return lang.get("tooltip.forgeweave.tier." + tier).getAsString();
    }

    private static JsonObject english() throws IOException {
        return JsonParser.parseString(Files.readString(projectRoot()
                .resolve("src/generated/resources/assets/forgeweave/lang/en_us.json"))).getAsJsonObject();
    }

    /** Same walk-up as {@code ApiSourceIsolationTest}: Gradle runs tests from the run directory. */
    private static Path projectRoot() {
        Path dir = Path.of("").toAbsolutePath();
        for (Path candidate = dir; candidate != null; candidate = candidate.getParent()) {
            if (Files.exists(candidate.resolve("settings.gradle"))) {
                return candidate;
            }
        }
        throw new AssertionError("could not locate project root (no settings.gradle found above " + dir + ")");
    }
}
