package dev.gkissel.forgeweave.client.throwing;

import java.util.Map;
import java.util.WeakHashMap;

import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.Minecraft;
import net.minecraft.client.model.ArmedModel;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLivingEvent;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.client.throwing.ThrowPose.Bone;

/**
 * What everybody else sees: the whole body throws. The pose goes on top of the one vanilla has just made, so a
 * player still walks, sneaks, rides and looks around.
 */
@EventBusSubscriber(modid = Forgeweave.MODID, value = Dist.CLIENT)
public final class ThirdPersonThrow {

    /** Where the torso turns, in the model's own space. */
    private static final float HIP = 12.0F;
    /** How much of the walking arm swing the hand with the weapon keeps while it is not aimed. */
    private static final float WALK_SWAY = 0.35F;
    /** Walking speed, from 0 to 1, at which nothing is left of the stance. */
    private static final float STANCE_WALK = 0.4F;
    /** Radians, squared, that tell another mod's arm from ours. */
    private static final float MOVED_ARM = 1.0E-4F;
    private static final Quaternionf STILL = new Quaternionf();
    /** The models that still have the last pose in them, and how it moved the torso. */
    private static final Map<HumanoidModel<?>, Matrix4f> MOVED = new WeakHashMap<>();

    private static boolean bareArm;
    /** The model the game itself is drawing. A mod that draws a body in its place cancels the event before it. */
    @Nullable
    private static EntityModel<?> drawing;

    /** {@code PlayerRenderer#renderHand} poses the whole model for the one arm it draws in first person, which has no part in this. */
    public static void withoutPose(Runnable pose) {
        bareArm = true;
        try {
            pose.run();
        } finally {
            bareArm = false;
        }
    }

    /** The end of {@code HumanoidModel#setupAnim}. */
    public static void pose(HumanoidModel<?> model, LivingEntity entity, float limbSwing, float limbSwingAmount) {
        if (MOVED.remove(model) != null) {
            putBack(model);
        }
        if (FirstPersonThrow.straighten(model) || bareArm || !(entity instanceof AbstractClientPlayer player)) {
            return;
        }
        double now = ThrowHands.now(player, partialTick());
        boolean first = true;
        for (InteractionHand hand : InteractionHand.values()) {
            ThrowHands.Side side = ThrowHands.body(player, hand);
            if (side != null && side.playback.active(now)) {
                apply(model, player, hand, side, now, limbSwing, limbSwingAmount, first);
                first = false;
            }
        }
    }

    /** Undoes what vanilla does not set anew each time. One model draws every player with the same width of arms. */
    private static void putBack(HumanoidModel<?> model) {
        for (ModelPart part : new ModelPart[] {model.head, model.body}) {
            part.x = part.getInitialPose().x;
            part.z = part.getInitialPose().z;
        }
        model.rightLeg.x = model.rightLeg.getInitialPose().x;
        model.leftLeg.x = model.leftLeg.getInitialPose().x;
        model.body.zRot = 0.0F;
        model.hat.copyFrom(model.head);
    }

    private static float partialTick() {
        return Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(true);
    }

    /** @param whole whether the body follows, and not only the arm with the weapon */
    private static void apply(HumanoidModel<?> model, AbstractClientPlayer player, InteractionHand hand, ThrowHands.Side side,
            double now, float limbSwing, float limbSwingAmount, boolean whole) {
        float weight = side.playback.weight(now);
        ThrowPose pose = side.playback.pose(side.view(false), now);
        boolean left = ThrowHands.isLeft(player, hand);
        ModelPart main = left ? model.leftArm : model.rightArm;
        ModelPart off = left ? model.rightArm : model.leftArm;
        Quaternionf torso = new Quaternionf();
        if (whole) {
            // Vanilla turns the body and moves the shoulders for a swing. The pose does its own.
            model.body.yRot *= 1.0F - weight;
            for (ModelPart arm : new ModelPart[] {model.rightArm, model.leftArm}) {
                arm.x = Mth.lerp(weight, arm.x, arm == model.rightArm ? -5.0F : 5.0F);
                arm.z = Mth.lerp(weight, arm.z, 0.0F);
            }
            STILL.slerp(toModel(pose.rotation(Bone.TORSO), left), weight, torso);
            Vector3f shift = toModel(pose.position(Bone.ROOT), left).mul(weight);
            Vector3f hip = new Vector3f(0.0F, HIP, model.rightLeg.z);
            Matrix4f lean = new Matrix4f().translate(shift).translate(hip).rotate(torso).translate(-hip.x, -hip.y, -hip.z);
            MOVED.put(model, lean);
            for (ModelPart part : new ModelPart[] {model.head, model.body, model.rightArm, model.leftArm}) {
                Vector3f at = lean.transformPosition(new Vector3f(part.x, part.y, part.z));
                part.setPos(at.x, at.y, at.z);
            }
            model.hat.copyFrom(model.head);
            rotate(model.body, new Quaternionf(torso).mul(rotation(model.body)));
            float stance = model.riding ? 0.0F : weight * Math.max(0.0F, 1.0F - limbSwingAmount / STANCE_WALK);
            leg(left ? model.leftLeg : model.rightLeg, pose.rotation(Bone.MAIN_LEG), left, stance, shift);
            leg(left ? model.rightLeg : model.leftLeg, pose.rotation(Bone.OFF_LEG), left, stance, shift);
        }
        Quaternionf look = STILL.slerp(new Quaternionf().rotationYXZ(model.head.yRot, model.head.xRot, 0.0F), pose.followLook,
                new Quaternionf());
        Quaternionf arm = new Quaternionf(look).mul(torso).mul(toModel(pose.rotation(Bone.MAIN_ARM), left));
        float sway = Mth.cos(limbSwing * 0.6662F + (left ? 0.0F : Mth.PI)) * limbSwingAmount * WALK_SWAY;
        if (model.attackTime > 0.0F && player.swingingArm == hand && side.playback.move() != null
                && !side.playback.move().throwing() && side.playback.move() != ThrowMove.JAB) {
            sway -= Mth.sin(model.attackTime * Mth.PI);
        }
        arm.rotateLocalX(sway * (1.0F - pose.followLook));
        rotate(main, rotation(main).slerp(arm, weight));
        side.arm.set(main.xRot, main.yRot, main.zRot);
        if (whole) {
            Quaternionf free = new Quaternionf(torso).mul(rotation(off));
            boolean empty = player.getItemInHand(hand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND
                    : InteractionHand.MAIN_HAND).isEmpty();
            rotate(off, free.slerp(new Quaternionf(look).mul(torso).mul(toModel(pose.rotation(Bone.OFF_ARM), left)),
                    empty ? weight * pose.offArm : 0.0F));
        }
    }

    private static void leg(ModelPart leg, Quaternionf pose, boolean left, float stance, Vector3f shift) {
        Quaternionf turn = STILL.slerp(toModel(pose, left), stance, new Quaternionf());
        rotate(leg, turn.mul(rotation(leg)));
        leg.x += shift.x * stance;
        leg.y += shift.y * stance;
        leg.z += shift.z * stance;
    }

    /** In the model y points down and the holder's right is at -x. */
    private static Quaternionf toModel(Quaternionf rotation, boolean left) {
        Quaternionf side = ThrowHands.mirrored(rotation, left);
        return side.set(-side.x, -side.y, side.z, side.w);
    }

    private static Vector3f toModel(Vector3f position, boolean left) {
        return ThrowHands.mirrored(position, left).mul(-1.0F, -1.0F, 1.0F);
    }

    private static Quaternionf rotation(ModelPart part) {
        return new Quaternionf().rotationZYX(part.zRot, part.yRot, part.xRot);
    }

    private static void rotate(ModelPart part, Quaternionf rotation) {
        Vector3f angles = angles(rotation);
        part.setRotation(angles.x, angles.y, angles.z);
    }

    /** The three angles a {@link ModelPart} turns by for this rotation. JOML's own {@code getEulerAnglesZYX} is degrees off. */
    static Vector3f angles(Quaternionf rotation) {
        Quaternionf q = new Quaternionf(rotation).normalize();
        return new Vector3f((float) Math.atan2(2.0F * (q.y * q.z + q.w * q.x), 1.0F - 2.0F * (q.x * q.x + q.y * q.y)),
                (float) Math.asin(Mth.clamp(2.0F * (q.w * q.y - q.x * q.z), -1.0F, 1.0F)),
                (float) Math.atan2(2.0F * (q.x * q.y + q.w * q.z), 1.0F - 2.0F * (q.y * q.y + q.z * q.z)));
    }

    /**
     * In place of {@code ItemInHandLayer#renderArmWithItem}. Not while the arm is somewhere else than {@link #pose}
     * left it: then another mod has a move of its own under way, as Better Combat for a blow, and the weapon is its too.
     *
     * @param model the holder's model, already posed
     * @return whether the hand was one of ours
     */
    public static boolean drawItem(@Nullable ArmedModel model, LivingEntity holder, ItemStack stack, HumanoidArm arm,
            PoseStack poseStack, MultiBufferSource buffers, int light) {
        if (model == null || !(holder instanceof AbstractClientPlayer player)) {
            return false;
        }
        InteractionHand hand = arm == player.getMainArm() ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND;
        ThrowHands.Side side = ThrowHands.body(player, hand);
        double now = ThrowHands.now(player, partialTick());
        if (side == null || !side.playback.active(now) || ThrowAnimations.of(stack) != side.animation) {
            return false;
        }
        if (model instanceof HumanoidModel<?> body) {
            ModelPart part = arm == HumanoidArm.LEFT ? body.leftArm : body.rightArm;
            if (side.arm.distanceSquared(part.xRot, part.yRot, part.zRot) > MOVED_ARM) {
                return false;
            }
        }
        ThrowPose pose = side.playback.pose(side.view(false), now);
        if (pose.weaponVisible()) {
            poseStack.pushPose();
            model.translateToHand(arm, poseStack);
            poseStack.mulPose(Axis.ZP.rotationDegrees(180.0F));
            ThrowHands.drawWeapon(player, stack, side.animation, side.view(false), pose, arm == HumanoidArm.LEFT, poseStack,
                    buffers, light);
            poseStack.popPose();
        }
        return true;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    static void startDrawing(RenderLivingEvent.Pre<?, ?> event) {
        drawing = event.getRenderer().getModel();
    }

    @SubscribeEvent
    static void stopDrawing(RenderLivingEvent.Post<?, ?> event) {
        drawing = null;
    }

    /**
     * Takes what hangs on the back along with the torso. Vanilla hangs a cape and an elytra on nothing. Not when
     * another mod draws a body of its own and only borrows these from vanilla, as Epic Fight does in battle mode.
     */
    public static void hangOnBack(EntityModel<?> model, PoseStack poseStack) {
        Matrix4f lean = model == drawing && model instanceof HumanoidModel<?> body ? MOVED.get(body) : null;
        if (lean != null) {
            poseStack.scale(1.0F / 16.0F, 1.0F / 16.0F, 1.0F / 16.0F);
            poseStack.mulPose(lean);
            poseStack.scale(16.0F, 16.0F, 16.0F);
        }
    }

    private ThirdPersonThrow() {}
}
