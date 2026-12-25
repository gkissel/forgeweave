package dev.gkissel.forgeweave.compat.rs2;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;

import com.refinedmods.refinedstorage.neoforge.api.RefinedStorageNeoForgeApi;

/** Which blocks are part of a Refined Storage network. This is in the mod's API, unlike what {@link AutocrafterPatterns} needs. */
final class NetworkBlocks {
    static boolean isNetwork(Level level, BlockPos pos, Direction side) {
        return level.getCapability(RefinedStorageNeoForgeApi.INSTANCE.getNetworkNodeContainerProviderCapability(), pos, side) != null;
    }

    private NetworkBlocks() {}
}
