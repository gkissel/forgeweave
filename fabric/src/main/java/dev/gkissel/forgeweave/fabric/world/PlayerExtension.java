package dev.gkissel.forgeweave.fabric.world;

import javax.annotation.Nullable;

import net.fabricmc.fabric.api.entity.FakePlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;

import dev.gkissel.forgeweave.fabric.event.MiningTarget;

/** Added to {@code Player}. */
public interface PlayerExtension {
    /** Whether the player may fly in the air at will, as in creative. */
    default boolean mayFly() {
        return ((Player) (Object) this).getAbilities().mayfly;
    }

    /** Opens one of our menus, whose client side reads what {@code data} writes. */
    default java.util.OptionalInt openMenu(net.minecraft.world.MenuProvider provider,
            java.util.function.Consumer<net.minecraft.network.RegistryFriendlyByteBuf> data) {
        return ((Player) (Object) this).openMenu(new dev.gkissel.forgeweave.fabric.menu.DataMenuProvider(provider, data));
    }

    default boolean isFakePlayer() {
        return this instanceof FakePlayer;
    }

    /** How fast the player mines {@code state}, for listeners that also want to know where it is. */
    default float getDestroySpeed(BlockState state, @Nullable BlockPos pos) {
        MiningTarget self = (MiningTarget) this;
        BlockPos before = self.forgeweave$mine(pos);
        try {
            return ((Player) this).getDestroySpeed(state);
        } finally {
            self.forgeweave$mine(before);
        }
    }
}
