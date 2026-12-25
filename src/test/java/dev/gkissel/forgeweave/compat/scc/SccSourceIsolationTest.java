package dev.gkissel.forgeweave.compat.scc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import org.junit.jupiter.api.Test;

/**
 * Super Cool Calculator is a compileOnly dependency with no runtime presence in CI (build.gradle), so a file
 * outside {@code compat/scc/} that names one of its types would crash a Forgeweave-only install as soon as
 * that file is loaded. It is also closed source, and only its {@code api} package is meant for others.
 *
 * <p>A plain text scan of the source tree, the shape {@code CreateSourceIsolationTest} has.
 */
class SccSourceIsolationTest {
    private static final Pattern SCC_TYPE = Pattern.compile("\\bde\\.scc\\.[a-zA-Z.]+");
    private static final String API = "de.scc.calculator.api.";
    /** The one package allowed to name the API. */
    private static final String ALLOWED_DIR = "dev/gkissel/forgeweave/compat/scc/";
    /** The one mixin, which has to name the class it changes and what that class works with. */
    private static final String MIXIN = ALLOWED_DIR + "mixin/OrderCheckMixin.java";
    /** Loaded without the mod, by {@code Forgeweave}, {@code CompatBlockEntities}, the GameTests and the mixin config. */
    private static final List<String> SCC_FREE = List.of("SccPort.java", "SccMixinPlugin.java");

    private static Path projectRoot() {
        Path dir = Path.of("").toAbsolutePath();
        for (Path candidate = dir; candidate != null; candidate = candidate.getParent()) {
            if (Files.exists(candidate.resolve("settings.gradle"))) {
                return candidate;
            }
        }
        throw new AssertionError("could not locate project root (no settings.gradle found above " + dir + ")");
    }

    /** Every mention of an SCC type in code, by file. Comments don't load classes. */
    private static List<String> mentions(java.util.function.Predicate<String> file, java.util.function.Predicate<String> type) throws IOException {
        Path root = projectRoot();
        List<String> found = new ArrayList<>();
        for (String sourceSet : List.of("src/main/java", "src/test/java", "src/gametest/java")) {
            Path scanDir = root.resolve(sourceSet);
            if (!Files.isDirectory(scanDir)) {
                continue;
            }
            try (Stream<Path> files = Files.walk(scanDir)) {
                for (Path java : files.filter(path -> path.toString().endsWith(".java")).toList()) {
                    String relative = root.relativize(java).toString().replace('\\', '/');
                    if (!file.test(relative) || relative.endsWith("SccSourceIsolationTest.java")) {
                        continue;
                    }
                    String code = Files.readString(java, StandardCharsets.UTF_8)
                            .replaceAll("(?s)/\\*.*?\\*/", "").replaceAll("//[^\n]*", "");
                    Matcher matcher = SCC_TYPE.matcher(code);
                    while (matcher.find()) {
                        if (type.test(matcher.group())) {
                            found.add(relative + ": " + matcher.group());
                        }
                    }
                }
            }
        }
        return found;
    }

    @Test
    void onlyTheSccPackageNamesScc() throws IOException {
        assertEquals(List.of(), mentions(file -> !file.contains(ALLOWED_DIR), type -> true),
                "only " + ALLOWED_DIR + " may name a type of Super Cool Calculator");
    }

    @Test
    void onlyTheApiPackageIsUsed() throws IOException {
        assertEquals(List.of(), mentions(file -> !file.endsWith(MIXIN), type -> !type.startsWith(API)),
                "only " + API + " is meant for other mods");
        assertTrue(!mentions(file -> true, type -> type.startsWith(API)).isEmpty(), "or this test looks for the wrong thing");
    }

    @Test
    void theHalfThatLoadsWithoutTheModNamesNone() throws IOException {
        assertEquals(List.of(), mentions(file -> SCC_FREE.stream().anyMatch(name -> file.endsWith("/" + name)), type -> true),
                SCC_FREE + " load on every install");
    }

    /** A mixin that can't be applied must not stop the game, and a dedicated server must not see it at all. */
    @Test
    void theMixinIsOptionalAndClientOnly() throws IOException {
        JsonObject config = JsonParser.parseString(Files.readString(projectRoot().resolve("src/main/resources/forgeweave.mixins.json"))).getAsJsonObject();
        assertFalse(config.get("required").getAsBoolean(), "a mixin that fails must be skipped");
        assertEquals(0, config.getAsJsonObject("injectors").get("defaultRequire").getAsInt(), "a method that is gone must be skipped");
        assertEquals("[\"OrderCheckMixin\"]", config.getAsJsonArray("client").toString(), "one client mixin");
        assertFalse(config.has("mixins") || config.has("server"), "nothing on a server");
        assertEquals("dev.gkissel.forgeweave.compat.scc.SccMixinPlugin", config.get("plugin").getAsString(), "nothing without SCC");
    }
}
