package dev.gkissel.forgeweave.client;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import dev.gkissel.forgeweave.jei.ModifierPanel;

/** The short lines of a modifier page in JEI and EMI, which are cut off with dots when they are too long. */
class ModifierPageTextTest {
    private static final String KEY = "jei.category.forgeweave.modifier_application.";

    @BeforeAll
    static void loadGlyphs() throws IOException {
        BookTextFitTest.loadGlyphs();
    }

    @ParameterizedTest
    @MethodSource("dev.gkissel.forgeweave.client.BookTextFitTest#languages")
    void everyLineFitsUnderTheArrow(String language) throws IOException {
        BookTextFitTest.load(language);
        assertFits("per_level", ModifierPanel.COST_WIDTH);
        assertFits("one_level", ModifierPanel.COST_WIDTH, "10");
        assertFits("levels", ModifierPanel.COST_WIDTH, "1", "10");
        assertFits("level_cap", ModifierPanel.LEVEL_WIDTH, "99");
        assertFits("restores", ModifierPanel.LEVEL_WIDTH, "900");
    }

    private static void assertFits(String key, int room, Object... numbers) {
        String text = String.format(BookTextFitTest.lang.get(KEY + key).getAsString(), numbers);
        assertTrue(BookTextFitTest.width(text) <= room,
                "\"" + text + "\" is " + BookTextFitTest.width(text) + " wide and has " + room);
    }
}
