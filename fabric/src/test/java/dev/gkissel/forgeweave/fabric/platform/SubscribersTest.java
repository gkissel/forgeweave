package dev.gkissel.forgeweave.fabric.platform;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

/** NeoForge finds {@code @EventBusSubscriber} classes by itself. {@link Subscribers} has to name them. */
class SubscribersTest {
    private static final Path SOURCES = Path.of("build/generated/sources/shared/dev/gkissel/forgeweave");
    private static final Pattern SUBSCRIBER = Pattern.compile(
            "^( *)@EventBusSubscriber\\(([^)]*)\\)\\s+(?:public |private |static |final |abstract )*class (\\w+)", Pattern.MULTILINE);

    @Test
    void everySubscriberIsListedOnItsSide() throws IOException {
        TreeSet<String> common = new TreeSet<>();
        TreeSet<String> client = new TreeSet<>();
        try (Stream<Path> files = Files.walk(SOURCES)) {
            for (Path file : files.filter(path -> path.toString().endsWith(".java")).toList()) {
                String outer = SOURCES.relativize(file).toString().replace('/', '.').replaceFirst("\\.java$", "");
                Matcher match = SUBSCRIBER.matcher(Files.readString(file));
                while (match.find()) {
                    String name = match.group(1).isEmpty() ? outer : outer + "$" + match.group(3);
                    (match.group(2).contains("Dist.CLIENT") ? client : common).add(name);
                }
            }
        }
        assertEquals(common, new TreeSet<>(Subscribers.COMMON));
        assertEquals(client, new TreeSet<>(Subscribers.CLIENT));
    }
}
