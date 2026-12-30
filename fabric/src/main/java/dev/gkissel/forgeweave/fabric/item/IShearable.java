package dev.gkissel.forgeweave.fabric.item;

import java.util.List;

import org.jspecify.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Shearable;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * Something shears work on. Added to vanilla's own {@link Shearable}, so every entity vanilla or another
 * mod lets shears cut is one. Vanilla drops the wool itself, which leaves nothing for the caller to drop.
 */
public interface IShearable {
    default boolean isShearable(@Nullable Player player, ItemStack tool, Level level, BlockPos pos) {
        return ((Shearable) this).readyForShearing();
    }

    /** @return the drops still to be spawned, always none */
    default List<ItemStack> onSheared(@Nullable Player player, ItemStack tool, Level level, BlockPos pos) {
        if (level instanceof ServerLevel server) {
            ((Shearable) this).shear(server, player == null ? SoundSource.BLOCKS : SoundSource.PLAYERS, tool);
        }
        return List.of();
    }

    default void spawnShearedDrop(ServerLevel level, BlockPos pos, ItemStack drop) {}
}
