package dev.gkissel.forgeweave.fabric.event;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

/** Whether a player's swing is a critical hit, and by how much. Posted for every swing that does damage. */
public final class CriticalHitEvent extends PlayerEvent {
    private final Entity target;
    private final boolean vanillaCritical;
    private boolean critical;
    private float multiplier;

    public CriticalHitEvent(Player player, Entity target, float multiplier, boolean critical) {
        super(player);
        this.target = target;
        this.vanillaCritical = critical;
        this.critical = critical;
        this.multiplier = multiplier;
    }

    public Entity getTarget() {
        return target;
    }

    public boolean isVanillaCritical() {
        return vanillaCritical;
    }

    public boolean isCriticalHit() {
        return critical;
    }

    public void setCriticalHit(boolean critical) {
        this.critical = critical;
    }

    /** What the damage is multiplied by if this is a critical hit. */
    public float getDamageMultiplier() {
        return multiplier;
    }

    public void setDamageMultiplier(float multiplier) {
        this.multiplier = multiplier;
    }
}
