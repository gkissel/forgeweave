package dev.gkissel.forgeweave.caster;

import java.util.LinkedHashMap;
import java.util.Map;

import javax.annotation.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;

/**
 * The storage mods that order from a Caster, and how to tell which of them a block next to one belongs to.
 * Each registers itself, so nothing here names their types.
 *
 * <p>ponytail: a mod is one network. Two AE2 networks at the same Hub share their results as if they were one,
 * and that takes the grid behind each block to tell apart.
 */
public final class OrderNetworks {

    /** Whether the block at {@code pos} is part of a network. {@code side} is the face of it that the Caster touches. */
    @FunctionalInterface
    public interface Test {
        boolean isPartOf(Level level, BlockPos pos, Direction side);
    }

    private static final Map<String, Test> NETWORKS = new LinkedHashMap<>();

    /** Called while mods are constructed, and only if the mod is there. */
    public static synchronized void register(String modid, Test test) {
        NETWORKS.put(modid, test);
    }

    /** The mod whose network the block at {@code pos} is part of, or {@code null} for a chest, a hopper or nothing. */
    @Nullable
    public static String at(@Nullable Level level, BlockPos pos, Direction side) {
        if (level == null || !level.isLoaded(pos)) {
            return null;
        }
        return NETWORKS.entrySet().stream().filter(entry -> entry.getValue().isPartOf(level, pos, side)).map(Map.Entry::getKey)
                .findFirst().orElse(null);
    }

    private OrderNetworks() {}
}
