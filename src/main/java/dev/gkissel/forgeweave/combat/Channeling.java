package dev.gkissel.forgeweave.combat;

import java.util.Map;

import com.google.common.collect.MapMaker;

import org.jetbrains.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;

import net.neoforged.neoforge.event.EventHooks;

import dev.gkissel.forgeweave.api.combat.CombatHit;
import dev.gkissel.forgeweave.api.combat.CombatSeam;

/**
 * The Channeling modifier (issue #1326): a hit may call lightning on its target. The bolt is only light and
 * sound, and the damage is dealt to the target alone, so nothing catches fire and nobody beside it is hurt.
 *
 * <p>A throw always calls it in a thunderstorm, and there it charges a creeper under the open sky, as the
 * real thing would. A jab has half the chance, is never certain, and calls one at most every
 * {@link #JAB_TICKS} ticks.
 *
 * @param chance a throw's chance in dry weather. Rain on the target doubles it
 */
public record Channeling(float chance) implements CombatSeam {

    public static final float DAMAGE = 5.0F;
    public static final int JAB_TICKS = 40;

    /** The last jab of each attacker that called lightning, in game time. Server thread only. */
    private static final Map<LivingEntity, Long> LAST_JAB = new MapMaker().weakKeys().makeMap();

    @Override
    public void onHit(CombatHit hit, float damageDealt) {
        ServerLevel level = hit.level();
        LivingEntity target = hit.target();
        if (!target.isDeadOrDying() && strikes(hit)) {
            strike(level, target, hit.attacker(), hit.isProjectile() && level.isThundering()
                    && level.canSeeSky(BlockPos.containing(target.getEyePosition())));
        }
    }

    /**
     * Lightning on {@code target}. The bolt never joins the level: vanilla's own would power a lightning rod
     * and scrape the copper under it even when it is only for show. Clients get it and play it by themselves.
     * Only those that have the chunk: any other would keep the bolt, and play it when the chunk arrives.
     *
     * <p>{@code EntityStruckByLightningEvent} is posted as for any strike, and a mod that cancels it, one
     * that protects an area for example, keeps the target from all of it. The damage is {@code attacker}'s, so
     * PvP rules and whoever asks about damage alone have their say as well.
     *
     * @param charges whether a creeper is charged by it
     */
    public static void strike(ServerLevel level, LivingEntity target, @Nullable LivingEntity attacker, boolean charges) {
        LightningBolt bolt = EntityType.LIGHTNING_BOLT.create(level, EntitySpawnReason.TRIGGERED);
        if (bolt == null) {
            return;
        }
        bolt.snapTo(target.position());
        bolt.setVisualOnly(true);
        if (attacker instanceof ServerPlayer player) {
            bolt.setCause(player);
        }
        ClientboundAddEntityPacket packet = new ClientboundAddEntityPacket(bolt, 0, bolt.blockPosition());
        level.getChunkSource().chunkMap.getPlayers(ChunkPos.containing(bolt.blockPosition()), false)
                .forEach(player -> player.connection.send(packet));
        if (EventHooks.onEntityStruckByLightning(target, bolt)) {
            return;
        }
        if (charges && target instanceof Creeper) {
            // The charge alone. Its damage would be lost in the time the throw keeps the target from being hurt again.
            int fire = target.getRemainingFireTicks();
            boolean invulnerable = target.isInvulnerable();
            target.setInvulnerable(true);
            target.thunderHit(level, bolt);
            target.setInvulnerable(invulnerable);
            target.setRemainingFireTicks(fire);
        }
        if (attacker instanceof Player player) {
            // The hit that called this only says so once it is over, and the lightning may kill before that.
            target.setLastHurtByPlayer(player, 100);
        }
        DamageSource lightning = level.damageSources().lightningBolt();
        SecondaryDamage.deal(target, attacker == null ? lightning : SecondaryDamage.creditedTo(attacker, lightning), DAMAGE);
    }

    private boolean strikes(CombatHit hit) {
        ServerLevel level = hit.level();
        float odds = level.isRainingAt(hit.target().blockPosition()) ? chance * 2.0F : chance;
        if (hit.isProjectile()) {
            return level.isThundering() || level.getRandom().nextFloat() < odds;
        }
        LivingEntity attacker = hit.attacker();
        Long last = attacker == null ? null : LAST_JAB.get(attacker);
        if (last != null && level.getGameTime() - last < JAB_TICKS || level.getRandom().nextFloat() >= odds / 2.0F) {
            return false;
        }
        if (attacker != null) {
            LAST_JAB.put(attacker, level.getGameTime());
        }
        return true;
    }
}
