package dev.gkissel.forgeweave.combat;

import org.jetbrains.annotations.Nullable;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.damagesource.DamageContainer;
import net.neoforged.neoforge.entity.PartEntity;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;

/**
 * Tells a blow that was not allowed from one that did nothing. {@code hurt} answers false for both, but a
 * shove or a fire that comes with the blow still belongs to a target that was only quick enough to take no
 * damage, and never to one that nobody may attack.
 *
 * <pre>
 * try (Refusal refusal = Refusal.watch(attacker, victim, source)) {
 *     victim.hurt(source, amount);
 *     if (!refusal.refused()) { ... }
 * }
 * </pre>
 *
 * <p>Refused is:
 *
 * <ul>
 *   <li>a player the attacker cannot harm, with PvP off or in a team without friendly fire;
 *   <li>a target for which another mod cancelled {@link AttackEntityEvent} or {@link LivingIncomingDamageEvent}.
 *       A blow that the target's own Forgeweave gear parried is not;
 *   <li>a target that is immune to {@code source} without being an invulnerable entity. Some mods answer there,
 *       before any event.
 * </ul>
 */
public final class Refusal implements AutoCloseable {

    /** The blow being dealt now. A blow can lead to another, so each remembers the one around it. Server thread only. */
    @Nullable
    private static Refusal current;
    /** The last blow {@link CombatSeams} cancelled itself. */
    @Nullable
    private static LivingIncomingDamageEvent parried;

    private static boolean asking;

    private final Entity victim;
    @Nullable
    private final Refusal around;
    private boolean refused;

    private Refusal(@Nullable Entity attacker, Entity victim, DamageSource source) {
        this.victim = bodyOf(victim);
        this.around = current;
        this.refused = attacker != victim && attacker instanceof Player player && victim instanceof Player other
                && !player.canHarmPlayer(other)
                || victim instanceof LivingEntity living && living.level() instanceof ServerLevel level
                        && living.isInvulnerableTo(level, source) && !living.isInvulnerable();
    }

    public static Refusal watch(@Nullable Entity attacker, Entity victim, DamageSource source) {
        return current = new Refusal(attacker, victim, source);
    }

    /**
     * Whether {@code author} may do something to {@code victim} that deals no damage, a fire or a shove alone.
     * There is no {@code hurt} to ask then, so this asks what a swing at the victim would, the swing and its
     * damage both, with 0 damage. Only a player is asked about.
     */
    public static boolean mayAffect(LivingEntity author, LivingEntity victim) {
        if (!(author instanceof Player player)) {
            return true;
        }
        DamageSource swing = player.damageSources().playerAttack(player);
        try (Refusal refusal = watch(player, victim, swing)) {
            if (!refusal.refused) {
                asking = true;
                try {
                    NeoForge.EVENT_BUS.post(new AttackEntityEvent(player, victim));
                    if (!refusal.refused) {
                        CommonHooks.onEntityIncomingDamage(victim, new DamageContainer(swing, 0.0F));
                    }
                } finally {
                    asking = false;
                }
            }
            return !refusal.refused;
        }
    }

    /** Whether the event going round is only {@link #mayAffect}'s question. */
    static boolean asking() {
        return asking;
    }

    public boolean refused() {
        return refused;
    }

    @Override
    public void close() {
        current = around;
    }

    static void parried(LivingIncomingDamageEvent event) {
        parried = event;
    }

    public static void register(IEventBus bus) {
        bus.addListener(EventPriority.LOWEST, true, AttackEntityEvent.class,
                event -> note(event.getTarget(), event.isCanceled()));
        bus.addListener(EventPriority.LOWEST, true, LivingIncomingDamageEvent.class, event -> {
            note(event.getEntity(), event.isCanceled() && event != parried);
            parried = null;
        });
    }

    private static void note(Entity victim, boolean canceled) {
        if (canceled && current != null && current.victim == bodyOf(victim)) {
            current.refused = true;
        }
    }

    /** The dragon rather than its wing, which is what its damage is about. */
    private static Entity bodyOf(Entity entity) {
        return entity instanceof PartEntity<?> part ? part.getParent() : entity;
    }
}
