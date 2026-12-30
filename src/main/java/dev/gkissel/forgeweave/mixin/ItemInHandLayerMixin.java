package dev.gkissel.forgeweave.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.model.ArmedModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

import dev.gkissel.forgeweave.client.throwing.ThirdPersonThrow;

/** Puts a weapon that is thrown where its animation has it, or nowhere right after the throw. */
@Mixin(ItemInHandLayer.class)
abstract class ItemInHandLayerMixin {

    @Inject(method = "renderArmWithItem", at = @At("HEAD"), cancellable = true)
    private void forgeweave$throwPose(LivingEntity holder, ItemStack stack, ItemDisplayContext context, HumanoidArm arm,
            PoseStack poseStack, MultiBufferSource buffers, int light, CallbackInfo info) {
        ArmedModel model = ((RenderLayer<?, ?>) (Object) this).getParentModel() instanceof ArmedModel armed ? armed : null;
        if (!stack.isEmpty() && ThirdPersonThrow.drawItem(model, holder, stack, arm, poseStack, buffers, light)) {
            info.cancel();
        }
    }
}
