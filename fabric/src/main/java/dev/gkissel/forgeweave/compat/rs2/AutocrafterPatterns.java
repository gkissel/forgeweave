package dev.gkissel.forgeweave.compat.rs2;

import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;

/** Stands in for the root project's class, which uses the NeoForge side of Refined Storage. */
final class AutocrafterPatterns {
    static List<SentPattern> sentThrough(Level level, BlockPos first) {
        return List.of();
    }

    private AutocrafterPatterns() {}
}
