package dev.gkissel.forgeweave.fabric.client.model;

import java.util.Iterator;
import java.util.List;

import net.minecraft.client.renderer.RenderType;

/** The render type of a block model. The game gives a block one, so the set has one too. */
public record ChunkRenderTypeSet(RenderType type) implements Iterable<RenderType> {
    public static ChunkRenderTypeSet of(RenderType type) {
        return new ChunkRenderTypeSet(type);
    }

    @Override
    public Iterator<RenderType> iterator() {
        return List.of(type).iterator();
    }
}
