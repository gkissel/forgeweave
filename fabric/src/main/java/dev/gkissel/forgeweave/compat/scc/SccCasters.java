package dev.gkissel.forgeweave.compat.scc;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

import dev.gkissel.forgeweave.block.AlloyCasterBlockEntity;
import dev.gkissel.forgeweave.block.CasterHubBlockEntity;
import dev.gkissel.forgeweave.block.SearedCasterBlockEntity;

/** Stands in for the root project's class, whose partner is a NeoForge mod. Nothing here is ever called. */
public final class SccCasters {
    public static SearedCasterBlockEntity seared(BlockPos pos, BlockState state) {
        return new SearedCasterBlockEntity(pos, state);
    }

    public static AlloyCasterBlockEntity alloy(BlockPos pos, BlockState state) {
        return new AlloyCasterBlockEntity(pos, state);
    }

    public static CasterHubBlockEntity hub(BlockPos pos, BlockState state) {
        return new CasterHubBlockEntity(pos, state);
    }

    private SccCasters() {}
}
