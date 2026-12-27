package dev.gkissel.forgeweave.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.Set;
import java.util.TreeSet;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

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
    static void loadGlyphsAndLang() throws IOException {
        BookTextFitTest.loadGlyphsAndLang();
    }

    @Test
    void everyRefusalAndErrorHasAShortText() {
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

    @Test
    void everyShortTextFitsTheTitleLine() {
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
}
