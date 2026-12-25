package dev.gkissel.forgeweave.compat.rs2;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

/**
 * Refined Storage is compileOnly and absent at runtime (build.gradle), so a class that names one of its
 * types crashes a Forgeweave-only install when it is loaded. No CI run has the mod, so only this catches it:
 * a text scan of every source file, which lets only {@link #ALLOWED_FILES} name one. That leaves
 * {@code ForgeweaveRs2Compat}, which loads on every install, on the checked side.
 */
class Rs2SourceIsolationTest {

    private static final String RS2_PACKAGE = "com.refinedmods";

    /** The sink, and what it reads the patterns with. Nothing loads the second but the first. */
    private static final List<String> ALLOWED_FILES = List.of("dev/gkissel/forgeweave/compat/rs2/CasterPatternSink.java",
            "dev/gkissel/forgeweave/compat/rs2/AutocrafterPatterns.java");

    private static Path projectRoot() {
        Path dir = Path.of("").toAbsolutePath();
        for (Path candidate = dir; candidate != null; candidate = candidate.getParent()) {
            if (Files.exists(candidate.resolve("settings.gradle"))) {
                return candidate;
            }
        }
        throw new AssertionError("could not locate project root (no settings.gradle found above " + dir + ")");
    }

    @Test
    void onlyThePatternSinkAndItsReaderNameARefinedStorageType() throws IOException {
        Path root = projectRoot();
        List<String> offenders = new ArrayList<>();

        for (String sourceSet : List.of("src/main/java", "src/test/java", "src/gametest/java")) {
            Path scanDir = root.resolve(sourceSet);
            if (!Files.isDirectory(scanDir)) {
                continue;
            }
            try (Stream<Path> files = Files.walk(scanDir)) {
                for (Path java : files.filter(path -> path.toString().endsWith(".java")).toList()) {
                    String relative = root.relativize(java).toString().replace('\\', '/');
                    if (ALLOWED_FILES.stream().anyMatch(relative::endsWith)) {
                        continue;
                    }
                    if (Files.readString(java, StandardCharsets.UTF_8).contains(RS2_PACKAGE + ".")) {
                        offenders.add(relative);
                    }
                }
            }
        }

        assertTrue(offenders.isEmpty(),
                "Refined Storage is compileOnly and absent at runtime, so only " + ALLOWED_FILES
                        + " may name a " + RS2_PACKAGE + " type (see ForgeweaveRs2Compat). Found it in:\n"
                        + String.join("\n", offenders));
    }
}
