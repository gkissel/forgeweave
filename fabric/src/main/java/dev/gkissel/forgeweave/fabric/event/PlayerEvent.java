package dev.gkissel.forgeweave.fabric.event;

import java.util.Optional;

import org.jspecify.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;

/** Something about one player. */
public abstract class PlayerEvent extends LivingEvent {
    protected PlayerEvent(Player player) {
        super(player);
    }

    @Override
    public Player getEntity() {
        return (Player) super.getEntity();
    }

    /** How fast the player mines a block, after everything vanilla counts. Canceled, they cannot. */
    public static final class BreakSpeed extends PlayerEvent implements ICancellableEvent {
        private final BlockState state;
        private final float original;
        private float speed;
        @Nullable
        private final BlockPos pos;

        public BreakSpeed(Player player, BlockState state, float original, @Nullable BlockPos pos) {
            super(player);
            this.state = state;
            this.original = original;
            this.speed = original;
            this.pos = pos;
        }

        public BlockState getState() {
            return state;
        }

        public float getOriginalSpeed() {
            return original;
        }

        public float getNewSpeed() {
            return speed;
        }

        public void setNewSpeed(float speed) {
            this.speed = speed;
        }

        /** Where the block is, or nothing when someone only asks about a kind of block. */
        public Optional<BlockPos> getPosition() {
            return Optional.ofNullable(pos);
        }
    }

    /** A player is in the world and ready. */
    public static final class PlayerLoggedInEvent extends PlayerEvent {
        public PlayerLoggedInEvent(ServerPlayer player) {
            super(player);
        }

        @Override
        public ServerPlayer getEntity() {
            return (ServerPlayer) super.getEntity();
        }
    }

    /** A player is leaving and has not been saved yet. */
    public static final class PlayerLoggedOutEvent extends PlayerEvent {
        public PlayerLoggedOutEvent(ServerPlayer player) {
            super(player);
        }

        @Override
        public ServerPlayer getEntity() {
            return (ServerPlayer) super.getEntity();
        }
    }

    /** A new player object takes over from an old one, after a death or on the way back from the End. */
    public static final class Clone extends PlayerEvent {
        private final ServerPlayer original;
        private final boolean death;

        public Clone(ServerPlayer player, ServerPlayer original, boolean death) {
            super(player);
            this.original = original;
            this.death = death;
        }

        @Override
        public ServerPlayer getEntity() {
            return (ServerPlayer) super.getEntity();
        }

        public ServerPlayer getOriginal() {
            return original;
        }

        public boolean isWasDeath() {
            return death;
        }
    }
}
