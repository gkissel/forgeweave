package dev.gkissel.forgeweave.fabric.platform.mixin.client;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.world.entity.HumanoidArm;

import dev.gkissel.forgeweave.fabric.client.EnumProxy;
import dev.gkissel.forgeweave.fabric.client.IArmPoseTransformer;

/** Moves the arms into a pose of ours, which the game knows nothing about. */
@Mixin(HumanoidModel.class)
abstract class HumanoidModelMixin<T extends HumanoidRenderState> {
    @Inject(method = "poseRightArm", at = @At("HEAD"), cancellable = true)
    private void forgeweave$poseRightArm(T state, CallbackInfo info) {
        forgeweave$pose(state, HumanoidArm.RIGHT, info);
    }

    @Inject(method = "poseLeftArm", at = @At("HEAD"), cancellable = true)
    private void forgeweave$poseLeftArm(T state, CallbackInfo info) {
        forgeweave$pose(state, HumanoidArm.LEFT, info);
    }

    private void forgeweave$pose(T state, HumanoidArm arm, CallbackInfo info) {
        IArmPoseTransformer transformer = EnumProxy.transformer(arm == HumanoidArm.RIGHT ? state.rightArmPose : state.leftArmPose);
        if (transformer != null) {
            transformer.applyTransform((HumanoidModel<?>) (Object) this, state, arm);
            info.cancel();
        }
    }
}
