package dev.gkissel.forgeweave.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.world.entity.LivingEntity;

import dev.gkissel.forgeweave.client.throwing.ThirdPersonThrow;

/** Keeps the thrown weapons' third-person pose off the bare arm and the arms around a map in first person. */
@Mixin(PlayerRenderer.class)
abstract class PlayerRendererMixin {

    @WrapOperation(method = "renderHand", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/model/PlayerModel;setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V"))
    private void forgeweave$bareArm(PlayerModel<?> model, LivingEntity player, float limbSwing, float limbSwingAmount,
            float age, float headYaw, float headPitch, Operation<Void> pose) {
        ThirdPersonThrow.withoutPose(() -> pose.call(model, player, limbSwing, limbSwingAmount, age, headYaw, headPitch));
    }
}
