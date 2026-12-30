package dev.gkissel.forgeweave.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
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

    /**
     * First person, for a weapon that stays in the hand and throws one of many (issue #1499): lifted and
     * leaned back while it is aimed. The model's own display settings hold it, point down.
     *
     * @param windUpTicks how long the weapon has to be held before it flies
     * @return whether this placed the item, which it only does while it is aimed; vanilla does the rest
     */
    static boolean moveInView(PoseStack poseStack, LocalPlayer player, HumanoidArm arm, float partial, int windUpTicks) {
        InteractionHand hand = arm == player.getMainArm() ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND;
        if (!player.isUsingItem() || player.getUsedItemHand() != hand) {
            return false;
        }
        float side = arm == HumanoidArm.RIGHT ? 1.0F : -1.0F;
        float raise = Mth.clamp((player.getTicksUsingItem() + partial) / windUpTicks, 0.0F, 1.0F);
        raise = raise * raise * (3.0F - 2.0F * raise);
        poseStack.translate(side * (0.56F - 0.04F * raise), -0.52F + 0.2F * raise, -0.72F + 0.06F * raise);
        poseStack.mulPose(Axis.ZP.rotationDegrees(-10.0F * side * raise));
        poseStack.mulPose(Axis.XP.rotationDegrees(16.0F * raise));
        return true;
    }

    private ThrownWeaponPose() {}
}
