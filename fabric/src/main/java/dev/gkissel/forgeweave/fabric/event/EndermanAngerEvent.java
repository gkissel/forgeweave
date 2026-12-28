package dev.gkissel.forgeweave.fabric.event;

import net.minecraft.world.entity.monster.Enderman;
import net.minecraft.world.entity.player.Player;

/** A player with nothing on that hides their eyes may be staring at an enderman. Canceled, they are not. */
public final class EndermanAngerEvent extends LivingEvent implements ICancellableEvent {
    private final Player player;

    public EndermanAngerEvent(Enderman enderman, Player player) {
        super(enderman);
        this.player = player;
    }

    @Override
    public Enderman getEntity() {
        return (Enderman) super.getEntity();
    }

    public Player getPlayer() {
        return player;
    }
}
