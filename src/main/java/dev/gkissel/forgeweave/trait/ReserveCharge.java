package dev.gkissel.forgeweave.trait;

import java.util.function.Consumer;

import net.minecraft.core.Holder;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

import dev.gkissel.forgeweave.api.combat.CombatHit;
import dev.gkissel.forgeweave.api.combat.CombatSeam;
import dev.gkissel.forgeweave.api.trait.Trait;
import dev.gkissel.forgeweave.combat.Shot;

/**
 * The weapon fills up by itself while it is in the main hand, and each full blow spends one charge for
 * extra damage (issue #1735's {@code deep_reserve}). It pays at the start of a fight and after a pause,
 * where {@code surging} pays on every blow.
 *
 * <p>One charge a swing, on the first target it strikes, and one a shot ({@link WielderState#beat}). A
 * tool with two rungs of the family uses the larger one.
 *
 * @param capacity how many charges the wielder can hold
 * @param rechargeTicks how long one charge takes to come back
 * @param damage what a charge adds to the blow that spends it
 */
public record ReserveCharge(int capacity, int rechargeTicks, float damage) implements Trait {

    @Override
    public void combatSeams(Consumer<CombatSeam> out) {
        out.accept(new CombatSeam() {
            @Override
            public float preHit(CombatHit hit, float originalDamage, float dealt) {
                return ready(hit) ? dealt + damage : dealt;
            }
        });
    }

    @Override
    public void inventoryTick(ItemStack stack, ServerLevel level, LivingEntity holder) {
        if (holder.getMainHandItem() != stack || !leads(stack)) {
            return;
        }
        WielderState state = WielderState.of(holder);
        state.charges = Math.min(state.charges, capacity);
        if (state.charges == capacity) {
            state.chargeProgress = 0;
        } else if (++state.chargeProgress >= rechargeTicks) {
            state.chargeProgress = 0;
            state.charges++;
            chime(holder, state.charges);
        }
    }

    @Override
    public void onCombatHit(CombatHit hit, float damageDealt) {
        if (ready(hit)) {
            WielderState state = WielderState.of(hit.attacker());
            state.charges--;
            state.chargeBeat = WielderState.beat(hit);
            TraitFeedback.fire(this, TraitFeedback.Kind.STRIKE, hit.level(), hit.target());
        }
    }

    private boolean ready(CombatHit hit) {
        if (hit.attacker() == null || !hit.isFullCharge() || Shot.drawPower(hit.source().getDirectEntity()) < 1.0F
                || !leads(hit.weapon())) {
            return false;
        }
        WielderState state = WielderState.of(hit.attacker());
        return state.charges > 0 && state.chargeBeat != WielderState.beat(hit);
    }

    /** Whether this is the largest reserve on {@code stack}. */
    private boolean leads(ItemStack stack) {
        for (Trait trait : ForgeweaveTraits.of(stack)) {
            if (trait instanceof ReserveCharge other && other.capacity > capacity) {
                return false;
            }
        }
        return true;
    }

    /** A quiet chime for the wielder alone, higher with every charge, since the reserve has no bar. */
    private void chime(LivingEntity holder, int charges) {
        if (holder instanceof ServerPlayer player && !TraitFeedback.resolve(this, TraitFeedback.Kind.WARD).silent()) {
            player.connection.send(new ClientboundSoundPacket(Holder.direct(SoundEvents.AMETHYST_BLOCK_CHIME),
                    SoundSource.PLAYERS, player.getX(), player.getY(), player.getZ(), 0.5F, 0.8F + 0.2F * charges,
                    player.getRandom().nextLong()));
        }
    }
}
