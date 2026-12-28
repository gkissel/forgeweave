package dev.gkissel.forgeweave.fabric.event;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

/** A player swings at something, before the swing's charge is read or reset. */
public final class AttackEntityEvent extends PlayerEvent implements ICancellableEvent {
    private final Entity target;

    public AttackEntityEvent(Player player, Entity target) {
        super(player);
        this.target = target;
    }

    public Entity getTarget() {
        return target;
    }
}
