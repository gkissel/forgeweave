package dev.gkissel.forgeweave.client;

import org.jetbrains.annotations.Nullable;

import net.minecraft.client.entity.ClientAvatarEntity;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Avatar;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.common.asm.enumextension.EnumProxy;
import net.neoforged.neoforge.client.IArmPoseTransformer;
import net.neoforged.neoforge.client.renderstate.AvatarRenderStateModifier;
import net.neoforged.neoforge.client.renderstate.RegisterRenderStateModifiersEvent;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.item.ToolItem;

/**
 * Both hands on the grip of a {@link ToolItem#TWO_HANDED} weapon in third person: carried point up in
 * front of the hip, and lifted across the chest while it is being used, which for the broadsword is the
 * parry. The off-hand item is not drawn meanwhile, because that hand is on the grip.
 *
 * <p>The sword follows the arm that holds it, so the angles place that arm first and bring the other
 * hand to the pommel. Better Combat poses the same arms after this and wins while it is animating.
 */
@EventBusSubscriber(modid = Forgeweave.MODID, value = Dist.CLIENT)
public final class TwoHandedPose {

    /** Named by {@code META-INF/enumextensions.json}. See {@link CrossbowChargeArmPose}. */
    public static final EnumProxy<HumanoidModel.ArmPose> PROXY =
            new EnumProxy<>(HumanoidModel.ArmPose.class, true, true, (IArmPoseTransformer) TwoHandedPose::apply);

    /** One arm's angles in degrees for a right-handed holder; a left-handed one mirrors yaw and roll. */
    private record Arm(float pitch, float yaw, float roll) {
        void set(ModelPart part, float side, float sway) {
            part.xRot = pitch * Mth.DEG_TO_RAD + sway;
            part.yRot = side * yaw * Mth.DEG_TO_RAD;
            part.zRot = side * roll * Mth.DEG_TO_RAD;
        }
    }

    private static final Arm CARRY_MAIN = new Arm(-50.0F, -30.0F, -25.0F);
    private static final Arm CARRY_OFF = new Arm(-49.0F, 60.0F, 0.0F);
    private static final Arm USE_MAIN = new Arm(-95.0F, -45.0F, 25.0F);
    private static final Arm USE_OFF = new Arm(-65.0F, 50.0F, 0.0F);

    /** How much of the walking arm swing the joined hands keep. */
    private static final float WALK_SWAY = 0.1F;

    /** @return the pose, or {@code null} for whatever vanilla would have chosen */
    @Nullable
    static HumanoidModel.ArmPose armPose(InteractionHand hand, ItemStack stack) {
        return hand == InteractionHand.MAIN_HAND && stack.is(ToolItem.TWO_HANDED) ? PROXY.getValue() : null;
    }

    private static void apply(HumanoidModel<?> model, HumanoidRenderState state, HumanoidArm arm) {
        float swing = state.currentSwing == null ? 0.0F : swing(state.swingAnimation, model.head.xRot);
        animate(model.rightArm, model.leftArm, arm, state.isUsingItem, swing);
    }

    /**
     * @param arm the arm that holds the weapon
     * @param swing added pitch of the other arm; vanilla swings the attacking arm itself, after this
     */
    static void animate(ModelPart rightArm, ModelPart leftArm, HumanoidArm arm, boolean using, float swing) {
        boolean right = arm == HumanoidArm.RIGHT;
        ModelPart main = right ? rightArm : leftArm;
        ModelPart off = right ? leftArm : rightArm;
        float side = right ? 1.0F : -1.0F;
        float sway = using ? 0.0F : main.xRot * WALK_SWAY;
        (using ? USE_MAIN : CARRY_MAIN).set(main, side, sway);
        (using ? USE_OFF : CARRY_OFF).set(off, side, sway + swing);
    }

    /** The pitch {@code HumanoidModel#setupAttackAnimation} is about to give the attacking arm. */
    private static float swing(float time, float headPitch) {
        if (time <= 0.0F) {
            return 0.0F;
        }
        float rest = (1.0F - time) * (1.0F - time);
        float drive = Mth.sin((1.0F - rest * rest) * Mth.PI) * 1.2F;
        return -drive + Mth.sin(time * Mth.PI) * (headPitch - 0.7F) * 0.75F;
    }

    /** The held-item layer draws what the render state holds, so an emptied off hand is not drawn. */
    @SubscribeEvent
    static void hideOffHandItem(RegisterRenderStateModifiersEvent event) {
        event.registerAvatarEntityModifier(new AvatarRenderStateModifier() {
            @Override
            public <T extends Avatar & ClientAvatarEntity> void accept(T avatar, AvatarRenderState state) {
                if (avatar.getMainHandItem().is(ToolItem.TWO_HANDED)) {
                    (state.mainArm == HumanoidArm.RIGHT ? state.leftHandItemState : state.rightHandItemState).clear();
                }
            }
        });
    }

    private TwoHandedPose() {}
}
