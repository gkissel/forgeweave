package dev.gkissel.forgeweave.fabric.client.model;

import net.minecraft.client.renderer.RenderType;

/** The render type of a block model. */
public record ChunkRenderTypeSet(RenderType type) {
    public static ChunkRenderTypeSet of(RenderType type) {
        return new ChunkRenderTypeSet(type);
    }
}
