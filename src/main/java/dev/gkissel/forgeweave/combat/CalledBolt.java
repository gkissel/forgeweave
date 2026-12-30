package dev.gkissel.forgeweave.combat;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;

import dev.gkissel.forgeweave.tool.AreaPermission;

/**
 * Lightning that a player called with a weapon. It is vanilla's bolt in all it does, but vanilla's leaves the
 * player out of it: the damage names nobody, and the fire and the scraped copper are nobody's doing. Here each
 * of them is the player's, so PvP rules and whoever protects a place are asked about that player.
 *
 * <p>Clients see an ordinary bolt, and a bolt is never saved.
 */
public final class CalledBolt extends LightningBolt {

    public CalledBolt(ServerLevel level) {
        super(EntityType.LIGHTNING_BOLT, level);
    }

    @Override
    public void tick() {
        if (level() instanceof ServerLevel level && getCause() != null) {
            AreaPermission.askForEachBlock(level, getCause(), super::tick);
        } else {
            super.tick();
        }
    }

    /** The damage this bolt deals to {@code struck}. The player who called it is struck as by any other. */
    public DamageSource credited(Entity struck, DamageSource source) {
        ServerPlayer cause = getCause();
        return cause == null || cause == struck ? source : SecondaryDamage.creditedTo(cause, source);
    }
}
