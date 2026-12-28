package dev.gkissel.forgeweave.fabric.event;

import net.minecraft.world.entity.player.Player;

/** A player's own tick, on both sides. */
public abstract class PlayerTickEvent extends PlayerEvent {
    protected PlayerTickEvent(Player player) {
        super(player);
    }

    public static final class Pre extends PlayerTickEvent {
        public Pre(Player player) {
            super(player);
        }
    }

    public static final class Post extends PlayerTickEvent {
        public Post(Player player) {
            super(player);
        }
    }
}
