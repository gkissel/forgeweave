package dev.gkissel.forgeweave.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import net.minecraft.client.gui.navigation.ScreenRectangle;

/**
 * The planner's title line is one line of a fixed width, whatever the GUI scale. Everything that can turn it
 * red has a short text that fits.
 */
class PlannerTitleTextTest {
    private static final String REFUSAL = "gui.forgeweave.modifier.";
    private static final String ERROR = "gui.forgeweave.planner.error.";
    private static final String TITLE = "gui.forgeweave.planner.title_says";

    /**
     * Station refusals a plan never meets. A plan brings the exact reagents its levels cost, and gems and
     * overslime are not modifiers.
     */
    private static final Set<String> NEVER_IN_A_PLAN = Set.of("invalid_reagent", "not_enough_reagents",
            "reagent_overshoot", "overslime_full", "overslime_unsupported", "no_sockets", "sockets_full", "gem_refused");

    @BeforeAll
    static void loadGlyphs() throws IOException {
        BookTextFitTest.loadGlyphs();
    }

    @Test
    void everyRefusalAndErrorHasAShortText() throws IOException {
        BookTextFitTest.load("en_us");
        Set<String> missing = new TreeSet<>();
        int seen = 0;
        for (String key : BookTextFitTest.lang.keySet()) {
            if (key.startsWith(REFUSAL) || key.startsWith(ERROR)) {
                String reason = key.substring(key.lastIndexOf('.') + 1);
                seen++;
                if (!NEVER_IN_A_PLAN.contains(reason) && !BookTextFitTest.lang.has(TITLE + "." + reason)) {
                    missing.add(key);
                }
            }
        }
        assertTrue(seen > 15, "non-vacuity: only " + seen + " refusals found");
        assertEquals(Set.of(), missing, "add a " + TITLE + ".* text, or say why a plan never meets it");
    }

    @ParameterizedTest
    @MethodSource("dev.gkissel.forgeweave.client.BookTextFitTest#languages")
    void everyShortTextFitsTheTitleLine(String language) throws IOException {
        BookTextFitTest.load(language);
        for (int[] window : new int[][] {{320, 240}, {427, 240}, {480, 270}, {640, 360}, {1920, 1080}}) {
            int room = PlannerLayout.of(window[0], window[1]).title().width();
            for (String key : BookTextFitTest.lang.keySet()) {
                if (key.startsWith(TITLE)) {
                    String text = BookTextFitTest.lang.get(key).getAsString().replace("%s", "9");
                    assertTrue(BookTextFitTest.width(text) <= room,
                            "\"" + text + "\" is " + BookTextFitTest.width(text) + " wide, the title line " + room);
                }
            }
        }
    }

    /** The buttons with a fixed width. A longer label is cut and only its tooltip has the rest. */
    @ParameterizedTest
    @MethodSource("dev.gkissel.forgeweave.client.BookTextFitTest#languages")
    void everyButtonShowsItsWholeLabel(String language) throws IOException {
        BookTextFitTest.load(language);
        PlannerLayout layout = PlannerLayout.of(427, 240);
        Map<String, ScreenRectangle> buttons = Map.of("pin", layout.pin(), "unpin", layout.pin(), "save", layout.save(),
                "delete", layout.delete(), "export", layout.export(), "import", layout.importCode(),
                "make_blueprint", layout.blueprint());
        buttons.forEach((key, button) -> assertButtonFits("gui.forgeweave.planner." + key, button));
        BookTextFitTest.lang.keySet().stream().filter(key -> key.startsWith("gui.forgeweave.planner.sort."))
                .forEach(key -> assertButtonFits(key, layout.sort()));
    }

    private static void assertButtonFits(String key, ScreenRectangle button) {
        String text = BookTextFitTest.lang.get(key).getAsString();
        int room = button.width() - PlannerWidgets.BUTTON_BORDER * 2;
        assertTrue(BookTextFitTest.width(text) <= room,
                key + " \"" + text + "\" is " + BookTextFitTest.width(text) + " wide, its button has " + room);
    }
}
