package dev.gkissel.forgeweave.fabric.data;

import java.util.List;

import net.minecraft.core.Holder;
import net.minecraft.core.component.BlockTransformer;

/** What axes, shovels and hoes turn blocks into. Fabric mods add to the game's own registry entries. */
public final class DataMapHooks {
    public static List<BlockTransformer.BlockTransformData> getAllTransformers(Holder<BlockTransformer> transformer) {
        return transformer.value().transforms();
    }

    private DataMapHooks() {}
}
