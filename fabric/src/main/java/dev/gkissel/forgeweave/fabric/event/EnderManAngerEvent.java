package dev.gkissel.forgeweave.fabric.event;

import net.minecraft.world.entity.monster.EnderMan;
import net.minecraft.world.entity.player.Player;

/** A player with nothing on that hides their eyes may be staring at an enderman. Canceled, they are not. */
public final class EnderManAngerEvent extends LivingEvent implements ICancellableEvent {
    private final Player player;

    public EnderManAngerEvent(EnderMan enderman, Player player) {
        super(enderman);
        this.player = player;
    }

    @Override
    public EnderMan getEntity() {
        return (EnderMan) super.getEntity();
    }

    public Player getPlayer() {
        return player;
    }
}
