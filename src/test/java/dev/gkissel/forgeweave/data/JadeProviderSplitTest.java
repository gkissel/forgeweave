package dev.gkissel.forgeweave.data;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;

/**
 * Since Minecraft 1.21.6 Jade throws on a class that is both a data provider and a component provider,
 * and then drops every Forgeweave line on the client. Jade is not on the test classpath, so this reads
 * the sources.
 */
class JadeProviderSplitTest {
    private static final Pattern IMPLEMENTS = Pattern.compile("class \\w+ implements ([^{]+)\\{");

    @Test
    void noProviderBothSendsDataAndDrawsTheTooltip() throws IOException {
        List<Path> sources;
        try (var files = Files.list(LocalizationAuditTest.projectRoot().resolve("src/main/java/dev/gkissel/forgeweave/jade"))) {
            sources = files.sorted().toList();
        }
        int dataProviders = 0;
        for (Path source : sources) {
            var declarations = IMPLEMENTS.matcher(Files.readString(source));
            while (declarations.find()) {
                if (declarations.group(1).contains("IServerDataProvider")) {
                    dataProviders++;
                    assertTrue(!declarations.group(1).contains("ComponentProvider"), source.getFileName().toString());
                }
            }
        }
        assertEquals(3, dataProviders, "the casting, Drying Rack and Caster data providers");
    }
}
