package dev.gkissel.forgeweave.savecompat;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import net.minecraft.gametest.framework.GameTestHelper;

import net.minecraft.gametest.framework.GameTest;
import dev.gkissel.forgeweave.fabric.gametest.support.GameTestHolder;

/**
 * Runs the root project's {@code SaveCompatCorpusTest} inside a Fabric game: everything a NeoForge world of
 * any earlier version saved has to load here and save again unchanged. Here rather than under JUnit, because
 * the items and blocks have to be registered.
 */
@GameTestHolder("forgeweave")
public final class SaveCompatGameTests {
    @GameTest(template = "empty", timeoutTicks = 400)
    public static void everythingNeoForgeSavedLoads(GameTestHelper helper) throws Exception {
        SaveCompatCorpusTest.bootstrapMinecraft();
        SaveCompatCorpusTest test = new SaveCompatCorpusTest();
        List<String> problems = new ArrayList<>();
        List<Path> fixtures = SaveCompatCorpusTest.corpus().toList();
        for (Path fixture : fixtures) {
            try {
                test.everyFixtureStillDecodes(fixture);
            } catch (Exception | AssertionError failure) {
                problems.add(fixture.getFileName() + ": " + failure.getMessage());
            }
        }
        test.aCorruptFixtureFailsToDecode();
        helper.assertTrue(problems.isEmpty(), problems.size() + " of " + fixtures.size() + " fixtures: " + problems);
        helper.succeed();
    }

    private SaveCompatGameTests() {}
}
