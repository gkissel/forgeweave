package dev.gkissel.forgeweave.combat;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.NeutralMob;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.piglin.Piglin;
import net.minecraft.world.entity.player.Player;

/** Who an effect around the wielder or the wearer reaches besides the one it is aimed at. */
public final class Bystanders {

    /** How long a player who traded blows with {@code self} counts as a foe: vanilla's own 5 seconds. */
    private static final int GRUDGE_TICKS = 100;

    /**
     * Whether {@code other} is an enemy of {@code self}: a monster, anything that is after {@code self}, or
     * a player who has just traded blows with {@code self}. Never an ally, somebody's pet, or a player that
     * {@code self} cannot hurt, and never the friend who only stands there: PvP is on by default.
     */
    public static boolean isFoe(LivingEntity self, LivingEntity other) {
        return canBeHurt(self, other) && (other instanceof Enemy
                || other instanceof Mob mob && mob.getTarget() == self
                || other instanceof Player && (self.getLastHurtByMob() == other || self.getLastHurtMob() == other
                        && self.tickCount - self.getLastHurtMobTimestamp() <= GRUDGE_TICKS));
    }

    /**
     * {@link #isFoe}, for harm that {@code self} does not aim: it spares a monster that can be calm, an enderman,
     * a piglin or a zombified piglin for example, unless it is after {@code self}.
     */
    public static boolean isAgainst(LivingEntity self, LivingEntity other) {
        return isFoe(self, other) && !((other instanceof NeutralMob || other instanceof Piglin)
                && other instanceof Mob mob && mob.getTarget() != self);
    }

    /** Whether {@code self} would be allowed to hurt {@code other}, and would not regret it. */
    public static boolean canBeHurt(LivingEntity self, LivingEntity other) {
        return other != self && other.isAlive() && other.isAttackable() && !(other instanceof ArmorStand)
                && !self.isAlliedTo(other)
                && !(other instanceof OwnableEntity pet && pet.getOwnerReference() != null)
                && !(self instanceof Player player && other instanceof Player rival && !player.canHarmPlayer(rival));
    }

    private Bystanders() {}
}
