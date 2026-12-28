package dev.gkissel.forgeweave.fabric.client.model;

import com.mojang.math.Transformation;

import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.core.Direction;
import net.minecraft.util.FastColor;

import org.joml.Vector3f;

/** The changes shared code makes to quads. */
public final class QuadTransformers {
    /** Moves, turns and scales. */
    public static IQuadTransformer applying(Transformation transformation) {
        return quad -> {
            int[] vertices = quad.getVertices().clone();
            Vector3f corner = new Vector3f();
            for (int offset = 0; offset < vertices.length; offset += IQuadTransformer.STRIDE) {
                corner.set(Float.intBitsToFloat(vertices[offset]), Float.intBitsToFloat(vertices[offset + 1]),
                        Float.intBitsToFloat(vertices[offset + 2]));
                transformation.getMatrix().transformPosition(corner);
                vertices[offset] = Float.floatToRawIntBits(corner.x);
                vertices[offset + 1] = Float.floatToRawIntBits(corner.y);
                vertices[offset + 2] = Float.floatToRawIntBits(corner.z);
            }
            Vector3f normal = transformation.getMatrix().transformDirection(quad.getDirection().step());
            return new BakedQuad(vertices, quad.getTintIndex(), Direction.getNearest(normal.x, normal.y, normal.z),
                    quad.getSprite(), quad.isShade());
        };
    }

    /** Colors every corner. */
    public static IQuadTransformer applyingColor(int argb) {
        int abgr = FastColor.ABGR32.fromArgb32(argb);
        return quad -> {
            BakedQuad colored = new BakedQuad(quad.getVertices().clone(), quad.getTintIndex(), quad.getDirection(),
                    quad.getSprite(), quad.isShade());
            for (int offset = IQuadTransformer.COLOR; offset < colored.getVertices().length; offset += IQuadTransformer.STRIDE) {
                colored.getVertices()[offset] = abgr;
            }
            return colored;
        };
    }

    private QuadTransformers() {}
}
