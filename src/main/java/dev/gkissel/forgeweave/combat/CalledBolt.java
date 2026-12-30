package dev.gkissel.forgeweave.combat;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;

import dev.gkissel.forgeweave.tool.AreaPermission;

/**
 * Lightning that a player called with a weapon. It is vanilla's bolt in all it does, and what it does is that
 * player's: the damage names them ({@code EntityMixin}), and each fire it sets, rod it powers and block of
 * copper it scrapes is asked for in their name ({@code LightningBoltMixin}).
 *
 * <p>Clients see an ordinary bolt, and a bolt is never saved.
 */
public final class CalledBolt extends LightningBolt {

    public CalledBolt(ServerLevel level) {
        super(EntityType.LIGHTNING_BOLT, level);
    }

    /** Runs {@code change}, a step of {@code bolt}'s that places blocks, and asks for them if it is one of ours. */
    public static void placing(LightningBolt bolt, Runnable change) {
        if (bolt instanceof CalledBolt called && called.getCause() != null && called.level() instanceof ServerLevel level) {
            AreaPermission.askForEachBlock(level, called.getCause(), change);
        } else {
            change.run();
        }
    }

    /** The damage this bolt deals to {@code struck}. The player who called it is struck as by any other. */
    public DamageSource credited(Entity struck, DamageSource source) {
        ServerPlayer cause = getCause();
        return cause == null || cause == struck ? source : SecondaryDamage.creditedTo(cause, source);
    }
}
