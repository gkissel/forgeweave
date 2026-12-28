package dev.gkissel.forgeweave.fabric.event;

import org.jspecify.annotations.Nullable;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

/** What a dead entity is worth, enchantments included. */
public final class LivingExperienceDropEvent extends LivingEvent implements ICancellableEvent {
    @Nullable
    private final Player attackingPlayer;
    private final int original;
    private int dropped;

    public LivingExperienceDropEvent(LivingEntity entity, @Nullable Player attackingPlayer, int original) {
        super(entity);
        this.attackingPlayer = attackingPlayer;
        this.original = original;
        this.dropped = original;
    }

    @Nullable
    public Player getAttackingPlayer() {
        return attackingPlayer;
    }

    public int getOriginalExperience() {
        return original;
    }

    public int getDroppedExperience() {
        return dropped;
    }

    public void setDroppedExperience(int dropped) {
        this.dropped = dropped;
    }
}
