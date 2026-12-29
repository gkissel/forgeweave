package dev.gkissel.forgeweave.client.tierspread;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;

import org.junit.jupiter.api.Test;

import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.SpriteLoader;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.Identifier;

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

    /** A picture that cannot be read, or that does not divide into frames, is not in the atlas. */
    @Test
    void aStripThatDidNotLoadIsTheMissingSpriteAndFitsNothing() {
        try (SpriteContents contents = MissingTextureAtlasSprite.create()) {
            Identifier name = Identifier.fromNamespaceAndPath("forgeweave", "block/idle/seared_bricks_1");
            TextureAtlasSprite missing = new TextureAtlasSprite(name, contents, 16, 16, 0, 0, 0) {};
            SpriteLoader.Preparations atlas = new SpriteLoader.Preparations(16, 16, 0, missing, Map.of(), CompletableFuture.completedFuture(null));
            assertSame(missing, IdleBricks.sprite(atlas, name));
            assertFalse(IdleBricks.fits(missing, missing));
        }
    }
}
