package dev.gkissel.forgeweave.client;

import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;

import dev.gkissel.forgeweave.combat.ForgeweaveInnates;
import dev.gkissel.forgeweave.item.TridentItem;

/**
 * How a weapon that is thrown moves in the hand (issue #1326), the one place a better animation has to go.
 * {@link SpearPose} draws the answer in first and third person. For now a jab is the spear's, and winding up
 * is vanilla's own trident arm with the weapon turned to match it.
 */
final class ThrownWeaponPose {

    /** Ticks a jab takes to get back to rest, whatever the attack speed. */
    private static final float JAB_TICKS = 14.0F;

    /** @param partial the part of a tick that has gone by since the last one */
    static SpearPose of(LivingEntity holder, InteractionHand hand, float partial) {
        if (holder.isUsingItem() && holder.getUsedItemHand() == hand) {
            return windUp(holder.getTicksUsingItem() + partial);
        }
        Integer jabbed = hand == InteractionHand.MAIN_HAND ? TridentItem.SWINGS.get(holder) : null;
        return jabbed == null ? SpearPose.REST : SpearPose.stab((holder.tickCount - jabbed + partial) / JAB_TICKS);
    }

    private static SpearPose windUp(float held) {
        float raise = Mth.clamp(held / ForgeweaveInnates.TRIDENT_THROW.windUpTicks(), 0.0F, 1.0F);
        return new SpearPose(raise, -0.35F * raise, 0.0F, 0.0F, raise);
    }

    private ThrownWeaponPose() {}
}
