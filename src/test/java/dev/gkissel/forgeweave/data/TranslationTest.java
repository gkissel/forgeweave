package dev.gkissel.forgeweave.data;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Keeps the translations in step with the generated {@code en_us.json}. A new or changed English text
 * has to reach every file here, or this fails. {@code docs/translation-pt_br.md} has the Portuguese
 * glossary.
 */
class TranslationTest {

    private static final Pattern ARGUMENT = Pattern.compile("%(?:\\d+\\$)?s|%%");
    private static final Pattern INDEX = Pattern.compile("%\\d+\\$s");
    private static final Pattern FORMAT_CODE = Pattern.compile("§.");
    private static final Pattern NUMBER = Pattern.compile("\\d+(?:\\.\\d+)?");
    private static final Pattern TICK = Pattern.compile("\\bticks?\\b", Pattern.CASE_INSENSITIVE);

    /** Names, units and codes that read the same in every language here. */
    private static final Set<String> NAMES = Set.of("Forgeweave", "Super Cool Calculator", "Refined Storage",
            "MoxieGrrl", "boni", "Jadedcat", "b", "kb", "mb", "%s mb", "%s mB", "%s: %s mB", "%s FE", "%s/%s FE", "%s x %s", "x%s");

    /**
     * What Portuguese leaves as it is on purpose: the one-word names of ores, alloys and other mods'
     * metals (the glossary's rule), the weapons Portuguese borrows, and the words both languages share.
     */
    private static final Set<String> SAME_IN_PORTUGUESE = Set.of(
            // This mod's ores and alloys.
            "Alumite", "Ardite", "Brimspar", "Cinderforge", "Daybrass", "Dreadalloy", "Duskspar", "Duskweld", "Embercast",
            "Emberweld", "Faultsteel", "Fulmenite", "Glowveil", "Hardcinder", "Hepatizon", "Hollowsteel", "Hollowstone",
            "Ironbrand", "Knightslime", "Manyullyn", "Mendalloy", "Mendstone", "Murkiron", "Nahuatl", "Nightshale",
            "Osgloglas", "Osmiridium", "Quakestone", "Resonite", "Riftalloy", "Shardline", "Skipalloy", "Starweld",
            "Stormalloy", "Sunsteel", "Tideiron", "Truesteel", "Voidglass", "Voidweld", "Voltcinder", "Warspar",
            // Other mods' materials.
            "Allthemodium", "Ambrosium", "Bedrockium", "Blazegold", "Celestigem", "Constantan", "Deorum", "Draconium",
            "Dragonyst", "Dreamwood", "Elementium", "Ferricore", "Fluix", "Gravitite", "Hihiirokane", "Imperium", "Inferium",
            "Insanium", "Invar", "Livingrock", "Livingwood", "Ludicrite", "Manasteel", "Mithril", "Necromium", "Prudentium", "Psigem", "Psimetal",
            "Soulium", "Supremium", "Terrasteel", "Tertium", "Thaumium", "Unobtainium", "Vibranium", "Wyvern", "Zanite",
            // Vanilla says these in Portuguese too.
            "Netherrack", "Slime",
            // Weapons, and words both languages share.
            "Glaive", "Kama", "Katana", "Kunai", "Shuriken", "Bronze", "Colossal", "Hacker", "Industrial", "Petramor", "Vintage",
            "Vital", "XP", "1 slot", "%s slots", "%sd %sh", "%sh %sm", "%sm %ss", "%s s");

    @ParameterizedTest
    @ValueSource(strings = {"pt_br", "zh_cn"})
    void hasExactlyTheEnglishKeys(String language) throws IOException {
        Map<String, String> english = english();
        Map<String, String> translated = translation(language);
        assertTrue(english.size() > 3500, "non-vacuity: only " + english.size() + " English texts");

        assertEquals(new TreeSet<>(), without(english.keySet(), translated.keySet()), "missing from " + language + ".json");
        assertEquals(new TreeSet<>(), without(translated.keySet(), english.keySet()), "no longer in English, still in "
                + language + ".json");
    }

    /** The order may change ({@code %2$s de %1$s}), the count and the literal percents may not. */
    @ParameterizedTest
    @ValueSource(strings = {"pt_br", "zh_cn"})
    void keepsEveryPlaceholder(String language) throws IOException {
        List<String> wrong = new ArrayList<>();
        forEachPair(language, (key, english, translated) -> {
            if (!arguments(english).equals(arguments(translated))) {
                wrong.add(key + ": \"" + english + "\" became \"" + translated + "\"");
            } else if (ARGUMENT.matcher(translated).find() && DescriptionStyleTest.decomposeFailure(translated) != null) {
                wrong.add(key + ": the game cannot format \"" + translated + "\"");
            }
        });
        assertEquals(List.of(), wrong);
    }

    /** A digit in the English sentence is a fact about the game, so it survives translation. */
    @ParameterizedTest
    @ValueSource(strings = {"pt_br", "zh_cn"})
    void keepsEveryNumberLineBreakAndFormatCode(String language) throws IOException {
        List<String> wrong = new ArrayList<>();
        forEachPair(language, (key, english, translated) -> {
            List<String> numbers = numbers(translated);
            List<String> lost = numbers(english).stream().filter(number -> !numbers.remove(number)).toList();
            if (!lost.isEmpty()) {
                wrong.add(key + " lost " + lost + ": \"" + translated + "\"");
            }
            if (english.lines().count() != translated.lines().count()) {
                wrong.add(key + " has " + translated.lines().count() + " lines, English " + english.lines().count());
            }
            if (!matches(FORMAT_CODE, english).equals(matches(FORMAT_CODE, translated))) {
                wrong.add(key + " has other § codes than English");
            }
        });
        assertEquals(List.of(), wrong);
    }

    @ParameterizedTest
    @ValueSource(strings = {"pt_br", "zh_cn"})
    void leavesNothingInEnglish(String language) throws IOException {
        Map<String, String> same = new TreeMap<>();
        forEachPair(language, (key, english, translated) -> {
            boolean allowed = NAMES.contains(english) || language.equals("pt_br") && SAME_IN_PORTUGUESE.contains(english);
            if (english.equals(translated) && hasWords(english) && !allowed) {
                same.put(key, english);
            }
        });
        assertEquals(Map.of(), same, "translate these, or name them in " + getClass().getSimpleName());
    }

    /** A name that got a translation comes off the list, so the list stays the glossary's. */
    @Test
    void everyNameLeftInPortugueseIsStillInUse() throws IOException {
        Map<String, String> english = english();
        Set<String> same = translation("pt_br").entrySet().stream()
                .filter(entry -> entry.getValue().equals(english.get(entry.getKey())))
                .map(Map.Entry::getValue)
                .collect(Collectors.toSet());
        assertEquals(new TreeSet<>(), without(SAME_IN_PORTUGUESE, same));
    }

    @ParameterizedTest
    @ValueSource(strings = {"pt_br", "zh_cn"})
    void hasNoDashes(String language) throws IOException {
        List<String> dashed = translation(language).entrySet().stream()
                .filter(entry -> entry.getValue().contains("—") || entry.getValue().contains("–"))
                .map(Map.Entry::toString)
                .toList();
        assertEquals(List.of(), dashed, "use a comma, a colon or a full stop");
    }

    /** The house style: a player counts seconds. The config names the unit it is set in, so it may say ticks. */
    @Test
    void portugueseCountsInSeconds() throws IOException {
        List<String> ticks = translation("pt_br").entrySet().stream()
                .filter(entry -> !entry.getKey().startsWith("forgeweave.configuration."))
                .filter(entry -> TICK.matcher(entry.getValue()).find())
                .map(Map.Entry::toString)
                .toList();
        assertEquals(List.of(), ticks);
    }

    private interface Check {
        void accept(String key, String english, String translated);
    }

    private static void forEachPair(String language, Check check) throws IOException {
        Map<String, String> translated = translation(language);
        english().forEach((key, english) -> {
            if (translated.containsKey(key)) {
                check.accept(key, english, translated.get(key));
            }
        });
    }

    private static Set<String> without(Set<String> all, Set<String> taken) {
        Set<String> rest = new TreeSet<>(all);
        rest.removeAll(taken);
        return rest;
    }

    private static boolean hasWords(String text) {
        return ARGUMENT.matcher(text).replaceAll("").chars().anyMatch(Character::isLetter);
    }

    private static List<String> arguments(String text) {
        return ARGUMENT.matcher(text).results().map(match -> match.group().equals("%%") ? "%%" : "%s").sorted().toList();
    }

    private static List<String> numbers(String text) {
        return new ArrayList<>(matches(NUMBER, FORMAT_CODE.matcher(INDEX.matcher(text).replaceAll("")).replaceAll("")
                .replaceAll("(\\d),(\\d{3})", "$1$2")));
    }

    private static List<String> matches(Pattern pattern, String text) {
        return pattern.matcher(text).results().map(match -> match.group()).toList();
    }

    private static Map<String, String> english() throws IOException {
        return read("src/generated/resources/assets/forgeweave/lang/en_us.json");
    }

    private static Map<String, String> translation(String language) throws IOException {
        return read("src/main/resources/assets/forgeweave/lang/" + language + ".json");
    }

    private static Map<String, String> read(String file) throws IOException {
        Path path = LocalizationAuditTest.projectRoot().resolve(file);
        JsonObject json = JsonParser.parseString(Files.readString(path, StandardCharsets.UTF_8)).getAsJsonObject();
        Map<String, String> texts = new TreeMap<>();
        json.entrySet().forEach(entry -> texts.put(entry.getKey(), entry.getValue().getAsString()));
        return texts;
    }
}
