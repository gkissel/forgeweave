package dev.gkissel.forgeweave.fabric.platform.mixin.client;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import dev.gkissel.forgeweave.fabric.client.EnumProxy;
import dev.gkissel.forgeweave.fabric.client.IArmPoseTransformer;

/** Moves the arms into a pose of ours, which the game knows nothing about. */
@Mixin(HumanoidModel.class)
abstract class HumanoidModelMixin<T extends LivingEntity> {
    @Shadow
    public HumanoidModel.ArmPose leftArmPose;
    @Shadow
    public HumanoidModel.ArmPose rightArmPose;

    @Inject(method = "poseRightArm", at = @At("HEAD"), cancellable = true)
    private void forgeweave$poseRightArm(T entity, CallbackInfo info) {
        forgeweave$pose(rightArmPose, entity, HumanoidArm.RIGHT, info);
    }

    @Inject(method = "poseLeftArm", at = @At("HEAD"), cancellable = true)
    private void forgeweave$poseLeftArm(T entity, CallbackInfo info) {
        forgeweave$pose(leftArmPose, entity, HumanoidArm.LEFT, info);
    }

    @Unique
    private void forgeweave$pose(HumanoidModel.ArmPose pose, T entity, HumanoidArm arm, CallbackInfo info) {
        IArmPoseTransformer transformer = EnumProxy.transformer(pose);
        if (transformer != null) {
            transformer.applyTransform((HumanoidModel<?>) (Object) this, entity, arm);
            info.cancel();
        }
    }
}
