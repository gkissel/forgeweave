package dev.gkissel.forgeweave.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;

import com.mojang.blaze3d.platform.NativeImage;

import org.junit.jupiter.api.Test;

import net.minecraft.client.model.geom.builders.UVPair;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.metadata.animation.FrameSize;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;

import net.neoforged.neoforge.client.model.quad.MutableQuad;

/** Marks on the shield, a solid model: they are painted on its faces and not laid over as a flat layer. */
class ShieldMarksTest {

    private static final int ATLAS = 32;

    private static final class Sprite extends TextureAtlasSprite {
        Sprite(NativeImage image, int x) {
            super(Identifier.withDefaultNamespace("atlas"), new SpriteContents(
                    Identifier.withDefaultNamespace("sprite" + x), new FrameSize(16, 16), image),
                    ATLAS, ATLAS, x, 0, 0);
        }
    }

    /** A face that shows pixels {@code left..left+4} by {@code 0..4} of {@code sprite}, at the middle of the model. */
    private static BakedQuad face(Direction direction, TextureAtlasSprite sprite, int left) {
        MutableQuad quad = new MutableQuad().setDirection(direction).setSprite(new Material.Baked(sprite, false)).setTintIndex(0);
        for (int vertex = 0; vertex < 4; vertex++) {
            quad.setPosition(vertex, 0.5f, 0.5f, 0.5f);
            quad.setUv(vertex, sprite.getU((left + (vertex / 2) * 4) / 16.0f), sprite.getV((vertex % 2) * 4 / 16.0f));
        }
        return quad.toBakedQuad();
    }

    @Test
    void aMarkIsPaintedOnTheFrontFacesItTouches() {
        NativeImage mark = new NativeImage(16, 16, true);
        mark.setPixel(2, 3, 0xFFFFFFFF);
        try (TextureClose plate = new TextureClose(new Sprite(new NativeImage(16, 16, true), 0));
                TextureClose painted = new TextureClose(new Sprite(mark, 16))) {
            List<BakedQuad> quads = ModifierOverlayModels.surfaceQuads(List.of(
                    face(Direction.SOUTH, plate.sprite(), 0), // the mark's pixel is on this one
                    face(Direction.SOUTH, plate.sprite(), 4), // not on this one
                    face(Direction.NORTH, plate.sprite(), 0)), // and never on the back
                    painted.sprite());

            assertEquals(1, quads.size());
            BakedQuad quad = quads.getFirst();
            assertEquals(painted.sprite(), quad.materialInfo().sprite());
            assertEquals(-1, quad.materialInfo().tintIndex(), "a mark keeps its own colors");
            assertEquals(0.502f, quad.position0().z(), 1.0E-5f, "just in front of the plate");
            assertEquals(painted.sprite().getU(0), UVPair.unpackU(quad.packedUV0()), 1.0E-5f);
        }
    }

    private record TextureClose(TextureAtlasSprite sprite) implements AutoCloseable {
        @Override
        public void close() {
            sprite.contents().close();
        }
    }
}
