package dev.gkissel.forgeweave.fabric.event;

import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.player.Player;

/** Something about a player's experience. */
public abstract class PlayerXpEvent extends PlayerEvent implements ICancellableEvent {
    protected PlayerXpEvent(Player player) {
        super(player);
    }

    /** A player touches an orb they may take. */
    public static final class PickupXp extends PlayerXpEvent {
        private final ExperienceOrb orb;

        public PickupXp(Player player, ExperienceOrb orb) {
            super(player);
            this.orb = orb;
        }

        public ExperienceOrb getOrb() {
            return orb;
        }
    }

    /** A player gets, or loses, points. */
    public static final class XpChange extends PlayerXpEvent {
        private int amount;

        public XpChange(Player player, int amount) {
            super(player);
            this.amount = amount;
        }

        public int getAmount() {
            return amount;
        }

        public void setAmount(int amount) {
            this.amount = amount;
        }
    }
}
