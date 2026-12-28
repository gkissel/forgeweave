package dev.gkissel.forgeweave.fabric.client.model;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.renderer.block.model.BakedQuad;

/** A change to finished quads. The numbers say where a corner's values are in {@link BakedQuad#getVertices()}. */
@FunctionalInterface
public interface IQuadTransformer {
    /** Values per corner. */
    int STRIDE = 8;
    int POSITION = 0;
    int COLOR = 3;
    int UV0 = 4;

    /** A changed copy of {@code quad}. */
    BakedQuad process(BakedQuad quad);

    /** Changes {@code quad} itself. */
    default void processInPlace(BakedQuad quad) {
        int[] changed = process(quad).getVertices();
        System.arraycopy(changed, 0, quad.getVertices(), 0, changed.length);
    }

    /** Whether the corners have a color of their own. */
    static boolean isColored(BakedQuad quad) {
        for (int offset = COLOR; offset < quad.getVertices().length; offset += STRIDE) {
            if (quad.getVertices()[offset] != -1) {
                return true;
            }
        }
        return false;
    }

    default List<BakedQuad> process(List<BakedQuad> quads) {
        List<BakedQuad> changed = new ArrayList<>(quads.size());
        quads.forEach(quad -> changed.add(process(quad)));
        return changed;
    }
}
