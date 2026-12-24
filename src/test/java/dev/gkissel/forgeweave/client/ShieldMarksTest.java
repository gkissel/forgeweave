package dev.gkissel.forgeweave.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;

import com.mojang.blaze3d.platform.NativeImage;

import org.junit.jupiter.api.Test;

import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.metadata.animation.FrameSize;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceMetadata;

import net.neoforged.neoforge.client.model.IQuadTransformer;

/** Marks on the shield, a solid model: they are painted on its faces and not laid over as a flat layer. */
class ShieldMarksTest {

    private static final int ATLAS = 32;

    private static final class Sprite extends TextureAtlasSprite {
        Sprite(NativeImage image, int x) {
            super(ResourceLocation.withDefaultNamespace("atlas"), new SpriteContents(
                    ResourceLocation.withDefaultNamespace("sprite" + x), new FrameSize(16, 16), image, ResourceMetadata.EMPTY),
                    ATLAS, ATLAS, x, 0);
        }
    }

    /** A face that shows pixels {@code left..left+4} by {@code 0..4} of {@code sprite}, at the middle of the model. */
    private static BakedQuad face(Direction direction, TextureAtlasSprite sprite, int left) {
        int[] vertices = new int[4 * IQuadTransformer.STRIDE];
        for (int vertex = 0; vertex < 4; vertex++) {
            int offset = vertex * IQuadTransformer.STRIDE;
            for (int axis = 0; axis < 3; axis++) {
                vertices[offset + axis] = Float.floatToRawIntBits(0.5f);
            }
            vertices[offset + IQuadTransformer.UV0] = Float.floatToRawIntBits(sprite.getU((left + (vertex / 2) * 4) / 16.0f));
            vertices[offset + IQuadTransformer.UV0 + 1] = Float.floatToRawIntBits(sprite.getV((vertex % 2) * 4 / 16.0f));
        }
        return new BakedQuad(vertices, 0, direction, sprite, true, false);
    }

    @Test
    void aMarkIsPaintedOnTheFrontFacesItTouches() {
        NativeImage mark = new NativeImage(16, 16, true);
        mark.setPixelRGBA(2, 3, 0xFFFFFFFF);
        try (TextureClose plate = new TextureClose(new Sprite(new NativeImage(16, 16, true), 0));
                TextureClose painted = new TextureClose(new Sprite(mark, 16))) {
            List<BakedQuad> quads = ModifierOverlayModels.surfaceQuads(List.of(
                    face(Direction.SOUTH, plate.sprite(), 0), // the mark's pixel is on this one
                    face(Direction.SOUTH, plate.sprite(), 4), // not on this one
                    face(Direction.NORTH, plate.sprite(), 0)), // and never on the back
                    painted.sprite());

            assertEquals(1, quads.size());
            BakedQuad quad = quads.getFirst();
            assertEquals(painted.sprite(), quad.getSprite());
            assertEquals(-1, quad.getTintIndex(), "a mark keeps its own colors");
            assertEquals(0.502f, Float.intBitsToFloat(quad.getVertices()[2]), 1.0E-5f, "just in front of the plate");
            assertEquals(painted.sprite().getU(0), Float.intBitsToFloat(quad.getVertices()[IQuadTransformer.UV0]), 1.0E-5f);
        }
    }

    private record TextureClose(TextureAtlasSprite sprite) implements AutoCloseable {
        @Override
        public void close() {
            sprite.contents().close();
        }
    }
}
