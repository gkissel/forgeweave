package dev.gkissel.forgeweave.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.world.entity.LivingEntity;

import dev.gkissel.forgeweave.client.throwing.ThirdPersonThrow;

/**
 * Lets the weapons that are thrown move the whole body. An {@code ArmPose} only runs for a hand that holds
 * something, before the swing and the sneaking are added, and a trident's hand is empty as soon as it is thrown.
 */
@Mixin(HumanoidModel.class)
abstract class HumanoidModelMixin<T extends LivingEntity> {

    @Inject(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", at = @At("TAIL"))
    private void forgeweave$throwPose(T entity, float limbSwing, float limbSwingAmount, float age, float headYaw, float headPitch,
            CallbackInfo info) {
        ThirdPersonThrow.pose((HumanoidModel<?>) (Object) this, entity, limbSwing, limbSwingAmount);
    }
}
