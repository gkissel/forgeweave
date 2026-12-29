package dev.gkissel.forgeweave.client.tierspread;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Collections;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

import net.minecraft.client.renderer.texture.TextureAtlasSprite;

/** When the atlas has to draw the idle strips. The sprites themselves do not matter for that. */
class IdleBricksTest {
    private static final Set<TextureAtlasSprite> IN_VIEW = Collections.singleton(null);

    private final IdleBricks.Strip strip = new IdleBricks.Strip(null, null);

    @Test
    void theAtlasDrawsEveryStripOnceAndThenNoneOnTheTitleScreen() {
        assertTrue(strip.shown, "its first frame");
        IdleBricks.rest(List.of(strip));
        assertFalse(strip.shown);
    }

    @Test
    void aStripIsDrawnWhileAChunkInViewHasIt() {
        IdleBricks.show(List.of(strip), true, IN_VIEW);
        assertFalse(strip.shown, "no chunk was built with it");
        strip.used = true;
        IdleBricks.show(List.of(strip), true, IN_VIEW);
        assertTrue(strip.shown);
        IdleBricks.show(List.of(strip), true, Collections.emptySet());
        assertFalse(strip.shown, "out of view");
    }

    @Test
    void withTheOptionOffNoneIsDrawnAndOnAgainItIsAtOnce() {
        strip.used = true;
        IdleBricks.show(List.of(strip), false, IN_VIEW);
        assertFalse(strip.shown);
        IdleBricks.show(List.of(strip), true, IN_VIEW);
        assertTrue(strip.shown);
    }

    @Test
    void nothingGoesOnAfterAWorldIsLeft() {
        strip.used = true;
        IdleBricks.show(List.of(strip), true, IN_VIEW);
        IdleBricks.rest(List.of(strip));
        assertFalse(strip.shown);
        IdleBricks.show(List.of(strip), true, IN_VIEW);
        assertFalse(strip.shown, "not before a chunk of the next world has it");
    }
}
