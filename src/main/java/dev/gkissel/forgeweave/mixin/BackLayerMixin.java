package dev.gkissel.forgeweave.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.renderer.entity.layers.CapeLayer;
import net.minecraft.client.renderer.entity.layers.ElytraLayer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;

import dev.gkissel.forgeweave.client.throwing.ThirdPersonThrow;

/** Keeps a cape or an elytra on the back of a player who leans into a throw. */
@Mixin({CapeLayer.class, ElytraLayer.class})
abstract class BackLayerMixin {

    @Inject(method = "render", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;pushPose()V",
            shift = At.Shift.AFTER))
    private void forgeweave$followTorso(CallbackInfo info, @Local(argsOnly = true) PoseStack poseStack) {
        ThirdPersonThrow.hangOnBack(((RenderLayer<?, ?>) (Object) this).getParentModel(), poseStack);
    }
}
