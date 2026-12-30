package dev.gkissel.forgeweave.compat.ae2;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;

import dev.gkissel.forgeweave.fabric.transfer.RegisterCapabilitiesEvent;

/** Stands in for the root project's class while Applied Energistics 2 has no Fabric build. */
final class CasterCraftingMachine {
    static void registerCapabilities(RegisterCapabilitiesEvent event) {}

    static boolean isNetwork(Level level, BlockPos pos, Direction side) {
        return false;
    }

    private CasterCraftingMachine() {}
}
