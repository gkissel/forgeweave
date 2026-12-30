package dev.gkissel.forgeweave.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.common.asm.enumextension.EnumProxy;
import net.neoforged.neoforge.client.IArmPoseTransformer;

import dev.gkissel.forgeweave.item.SpearItem;
import dev.gkissel.forgeweave.item.TridentItem;
import dev.gkissel.forgeweave.tool.SpearTier;

/**
 * How a held spear moves (issue #1261): upright and leaning forward at rest, driven out point first on a
 * stab, leveled at the hip on a charge. Our own animation, after the way vanilla's 1.21.11 spear reads.
 *
 * <p>One pose is four numbers, worked out from the stab or the charge in progress and then used three
 * times: for the arm ({@link #poseArm}), for the spear in that arm ({@link #moveInHand}, called from
 * {@link SpearHeldModel}, since 1.21.1 has no hook for an item in a third-person hand) and for the whole
 * view in first person ({@link #moveInView}).
 *
 * <p>The charge follows {@link SpearTier}'s stages so its holder can see them run out: the spear shakes
 * once it no longer unseats riders, droops once it no longer knocks back, and goes back up when it is spent.
 *
 * @param level 0 at rest, 1 with the point leveled at what the holder looks at
 * @param thrust how far forward the spear is driven, negative while it is drawn back
 * @param droop 0 to 1, the tired point sinking
 * @param shake -1 to 1
 * @param raise 0 to 1, lifted over the shoulder for a throw ({@link ThrownWeaponPose})
 */
public record SpearPose(float level, float thrust, float droop, float shake, float raise) {

    static final SpearPose REST = new SpearPose(0.0F, 0.0F, 0.0F, 0.0F);

    private SpearPose(float level, float thrust, float droop, float shake) {
        this(level, thrust, droop, shake, 0.0F);
    }

    /** Named by {@code META-INF/enumextensions.json}, which FML reads to add the constant. See {@link CrossbowChargeArmPose}. */
    public static final EnumProxy<HumanoidModel.ArmPose> PROXY =
            new EnumProxy<>(HumanoidModel.ArmPose.class, false, (IArmPoseTransformer) SpearPose::poseArm);

    /** Degrees that turn the resting point forward again when the arm goes up. */
    private static final float RAISED = 154.0F;
    /** Ticks over which each stage of the charge fades into the next. */
    private static final float STAGE_FADE = 20.0F;

    /** The pose of the spear {@code holder} has in {@code arm}, this frame. */
    static SpearPose of(LivingEntity holder, HumanoidArm arm) {
        InteractionHand hand = arm == holder.getMainArm() ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND;
        ItemStack stack = holder.getItemInHand(hand);
        float partial = Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(true);
        if (stack.getItem() instanceof TridentItem) {
            return ThrownWeaponPose.of(holder, hand, partial);
        }
        if (!(stack.getItem() instanceof SpearItem)) {
            return REST;
        }
        SpearTier tier = SpearTier.of(stack);
        if (holder.isUsingItem() && holder.getUsedItemHand() == hand) {
            return charge(tier, holder.getTicksUsingItem() + partial);
        }
        Integer swung = hand == InteractionHand.MAIN_HAND ? SpearItem.SWINGS.get(holder) : null;
        return swung == null ? REST : stab((holder.tickCount - swung + partial) / (tier.cooldown() * 20.0F));
    }

    /** @param progress 0 at the click, 1 when the next stab is ready */
    static SpearPose stab(float progress) {
        if (progress <= 0.0F || progress >= 1.0F) {
            return REST;
        }
        float drawBack = ease(progress, 0.0F, 0.06F);
        float drive = ease(progress, 0.06F, 0.2F);
        float recover = ease(progress, 0.4F, 1.0F);
        return new SpearPose(drawBack - recover, -0.4F * drawBack + 1.4F * drive - recover, 0.0F, 0.0F);
    }

    static SpearPose charge(SpearTier tier, float held) {
        float raise = held / tier.delay();
        float ticks = held - tier.delay();
        float tired = ease(ticks, tier.dismountTicks() - STAGE_FADE, tier.dismountTicks());
        float spent = ease(ticks, tier.knockbackTicks() - STAGE_FADE, tier.knockbackTicks());
        float done = ease(ticks, tier.damageTicks() - STAGE_FADE / 2.0F, tier.damageTicks());
        return new SpearPose(ease(raise, 0.0F, 1.0F) - done, 0.5F * (ease(raise, 0.3F, 1.0F) - done), spent - done,
                (tired - done) * Mth.sin(held * 0.5F));
    }

    /** 0 up to {@code from}, 1 past {@code to}, smooth in between. */
    private static float ease(float value, float from, float to) {
        float part = Mth.clamp((value - from) / (to - from), 0.0F, 1.0F);
        return part * part * (3.0F - 2.0F * part);
    }

    /**
     * {@code IArmPoseTransformer#applyTransform}. The arm follows the head, which is where the point goes.
     *
     * <p>Clearing {@code attackTime} is what keeps the stab a stab: {@code HumanoidModel#setupAnim} swings
     * the attacking arm over the top right after this, and skips it at 0. Only for the arm that struck, so
     * a torch placed with the other hand still swings.
     */
    private static void poseArm(HumanoidModel<?> model, LivingEntity holder, HumanoidArm arm) {
        SpearPose pose = of(holder, arm);
        ModelPart part = arm == HumanoidArm.RIGHT ? model.rightArm : model.leftArm;
        float side = side(arm);
        float pitch = -44.0F - 30.0F * pose.level + 60.0F * Math.max(0.0F, -pose.thrust) + 14.0F * pose.droop;
        if (holder.isFallFlying() || model.swimAmount > 0.0F) {
            pitch -= 55.0F; // The body lies flat, and the arm has to reach past the head.
        }
        part.xRot = Mth.clamp(pitch * Mth.DEG_TO_RAD + model.head.xRot, -120.0F * Mth.DEG_TO_RAD, 30.0F * Mth.DEG_TO_RAD);
        part.yRot = Mth.clamp((-6.0F + 1.5F * pose.shake) * side * Mth.DEG_TO_RAD + model.head.yRot,
                -60.0F * Mth.DEG_TO_RAD, 60.0F * Mth.DEG_TO_RAD);
        part.zRot = 0.0F;
        boolean struckWithThisArm = (holder.swingingArm == InteractionHand.MAIN_HAND) == (arm == holder.getMainArm());
        if (struckWithThisArm) {
            model.attackTime = 0.0F;
        }
    }

    /** Third person, in the hand's own space: forward along the spear is -z, and the point tips down about x. */
    void moveInHand(PoseStack poseStack) {
        if (raise > 0.0F) { // Vanilla's throwing pose has the arm straight up from its first tick.
            poseStack.rotateAround(Axis.XP.rotationDegrees(RAISED), 0.0F, 0.0F, 0.125F);
            return;
        }
        poseStack.translate(0.0F, 0.0F, -0.38F * thrust);
        poseStack.rotateAround(Axis.XP.rotationDegrees(-62.0F * level), 0.0F, 0.0F, 0.125F);
    }

    /**
     * First person, in place of everything vanilla does to a held item there.
     *
     * @param equip vanilla's lowering of the hand, which a stab also starts: the cooldown drives it. A
     *     spear stays in view while it stabs, so only a change of item lowers it
     */
    static void moveInView(PoseStack poseStack, LocalPlayer player, HumanoidArm arm, float equip) {
        SpearPose pose = of(player, arm);
        float side = side(arm);
        float lowered = pose == REST ? equip : 0.0F;
        poseStack.translate(side * 0.56F, -0.52F - 0.6F * lowered, -0.72F);
        poseStack.translate(side * (0.1F * pose.level + 0.006F * pose.shake), -0.06F * pose.level - 0.04F * pose.droop,
                -0.5F * pose.thrust);
        poseStack.translate(side * 0.12F * pose.raise, 0.28F * pose.raise, 0.1F * pose.raise);
        poseStack.rotateAround(Axis.XP.rotationDegrees(-66.0F * pose.level - 12.0F * pose.droop + pose.shake),
                0.0F, 0.1F, 0.0F);
    }

    private static float side(HumanoidArm arm) {
        return arm == HumanoidArm.RIGHT ? 1.0F : -1.0F;
    }
}
