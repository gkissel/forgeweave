package dev.gkissel.forgeweave.compat;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

import net.neoforged.fml.ModList;

import dev.gkissel.forgeweave.block.AlloyCasterBlockEntity;
import dev.gkissel.forgeweave.block.CasterHubBlockEntity;
import dev.gkissel.forgeweave.block.SearedCasterBlockEntity;
import dev.gkissel.forgeweave.compat.scc.SccCasters;
import dev.gkissel.forgeweave.compat.scc.SccPort;

/**
 * {@link CompatItems} for block entities: the classes that depend on which other mods are installed. Super
 * Cool Calculator asks a machine's block entity which steps it runs and which tools it holds, through an
 * interface of its own, so with that mod the Casters and the Caster Hub are subclasses that implement it (issue #1328).
 *
 * <p>The branch is here and the {@code new} is in {@link SccCasters} for the reason {@code CompatItems}
 * gives: a method that builds the subclass can't be verified without loading it, and it can't load without
 * the mod.
 */
public final class CompatBlockEntities {
    private static final boolean SCC = ModList.get().isLoaded(SccPort.MODID);

    public static SearedCasterBlockEntity searedCaster(BlockPos pos, BlockState state) {
        return SCC ? SccCasters.seared(pos, state) : new SearedCasterBlockEntity(pos, state);
    }

    public static AlloyCasterBlockEntity alloyCaster(BlockPos pos, BlockState state) {
        return SCC ? SccCasters.alloy(pos, state) : new AlloyCasterBlockEntity(pos, state);
    }

    public static CasterHubBlockEntity casterHub(BlockPos pos, BlockState state) {
        return SCC ? SccCasters.hub(pos, state) : new CasterHubBlockEntity(pos, state);
    }

    private CompatBlockEntities() {}
}
