package dev.gkissel.forgeweave.compat.rs2;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;

/** Stands in for the root project's class, which uses the NeoForge side of Refined Storage. */
final class CasterPatternSink {
    static void register() {}

    static boolean isNetwork(Level level, BlockPos pos, Direction side) {
        return false;
    }

    private CasterPatternSink() {}
}
