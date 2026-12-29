package dev.gkissel.forgeweave.fabric.client.model;

import com.mojang.math.Transformation;

import org.joml.Vector3f;
import org.joml.Vector3fc;

import net.minecraft.client.model.geom.builders.UVPair;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.core.Direction;

/** Changes to a finished quad, each giving a new one. */
public final class QuadTransforms {
    /** {@code quad} moved, turned and scaled. */
    public static BakedQuad applyTransformation(BakedQuad quad, Transformation transformation) {
        Vector3fc[] corners = new Vector3fc[BakedQuad.VERTEX_COUNT];
        for (int i = 0; i < corners.length; i++) {
            corners[i] = transformation.getMatrix().transformPosition(quad.position(i), new Vector3f());
        }
        Vector3f normal = transformation.getMatrix().transformDirection(quad.direction().step());
        return new BakedQuad(corners[0], corners[1], corners[2], corners[3],
                quad.packedUV0(), quad.packedUV1(), quad.packedUV2(), quad.packedUV3(),
                Direction.getApproximateNearest(normal.x, normal.y, normal.z), quad.materialInfo());
    }

    /** {@code quad} drawing the same part of {@code target} that it drew of its own sprite. */
    public static BakedQuad retexture(BakedQuad quad, TextureAtlasSprite target, int tintIndex) {
        BakedQuad.MaterialInfo old = quad.materialInfo();
        BakedQuad.MaterialInfo info = BakedQuad.MaterialInfo.of(new Material.Baked(target, false), target.transparency(),
                tintIndex, old.shadeDirectionOverride(), old.lightEmission());
        return new BakedQuad(quad.position0(), quad.position1(), quad.position2(), quad.position3(),
                move(quad.packedUV0(), old.sprite(), target), move(quad.packedUV1(), old.sprite(), target),
                move(quad.packedUV2(), old.sprite(), target), move(quad.packedUV3(), old.sprite(), target),
                quad.direction(), info);
    }

    private static long move(long uv, TextureAtlasSprite from, TextureAtlasSprite to) {
        float u = (UVPair.unpackU(uv) - from.getU0()) / (from.getU1() - from.getU0());
        float v = (UVPair.unpackV(uv) - from.getV0()) / (from.getV1() - from.getV0());
        return UVPair.pack(to.getU(u), to.getV(v));
    }

    private QuadTransforms() {}
}
