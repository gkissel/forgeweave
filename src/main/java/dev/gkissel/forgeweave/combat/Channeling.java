package dev.gkissel.forgeweave.combat;

import java.util.Map;

import com.google.common.collect.MapMaker;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Creeper;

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
        if (target.isDeadOrDying() || !strikes(hit)) {
            return;
        }
        LightningBolt bolt = EntityType.LIGHTNING_BOLT.create(level);
        if (bolt == null) {
            return;
        }
        bolt.moveTo(target.position());
        bolt.setVisualOnly(true);
        if (hit.attacker() instanceof ServerPlayer player) {
            bolt.setCause(player);
        }
        level.addFreshEntity(bolt);
        if (target instanceof Creeper && hit.isProjectile() && level.isThundering()
                && level.canSeeSky(BlockPos.containing(target.getEyePosition()))) {
            int fire = target.getRemainingFireTicks();
            target.thunderHit(level, bolt);
            target.setRemainingFireTicks(fire);
        }
        SecondaryDamage.deal(target, level.damageSources().lightningBolt(), DAMAGE);
    }

    private boolean strikes(CombatHit hit) {
        ServerLevel level = hit.level();
        float odds = level.isRainingAt(hit.target().blockPosition()) ? chance * 2.0F : chance;
        if (hit.isProjectile()) {
            return level.isThundering() || level.random.nextFloat() < odds;
        }
        LivingEntity attacker = hit.attacker();
        Long last = attacker == null ? null : LAST_JAB.get(attacker);
        if (last != null && level.getGameTime() - last < JAB_TICKS || level.random.nextFloat() >= odds / 2.0F) {
            return false;
        }
        if (attacker != null) {
            LAST_JAB.put(attacker, level.getGameTime());
        }
        return true;
    }
}
