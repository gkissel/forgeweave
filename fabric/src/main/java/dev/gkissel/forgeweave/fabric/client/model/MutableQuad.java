package dev.gkissel.forgeweave.fabric.client.model;

import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.sprite.Material;

/** A quad to be changed. Only the changes we make. */
public final class MutableQuad {
    private BakedQuad quad;

    public MutableQuad setFrom(BakedQuad quad) {
        this.quad = quad;
        return this;
    }

    /** Draws the same part of another sprite. */
    public MutableQuad setSpriteAndMoveUv(Material.Baked material) {
        quad = QuadTransforms.retexture(quad, material.sprite(), quad.materialInfo().tintIndex());
        return this;
    }

    public BakedQuad toBakedQuad() {
        return quad;
    }
}
