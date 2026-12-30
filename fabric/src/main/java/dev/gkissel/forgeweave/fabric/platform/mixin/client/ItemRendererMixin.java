package dev.gkissel.forgeweave.fabric.platform.mixin.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.renderer.block.model.ItemTransform;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.world.item.ItemDisplayContext;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import dev.gkissel.forgeweave.fabric.client.model.BakedModelWrapper;

/** Lets our tools place themselves and swap in the model for where they are drawn. */
@Mixin(ItemRenderer.class)
abstract class ItemRendererMixin {
    @WrapOperation(method = "render", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/block/model/ItemTransform;apply(ZLcom/mojang/blaze3d/vertex/PoseStack;)V"))
    private void forgeweave$place(ItemTransform transform, boolean left, PoseStack poses, Operation<Void> original,
            @Local(argsOnly = true) ItemDisplayContext context, @Local(argsOnly = true) LocalRef<BakedModel> model) {
        if (model.get() instanceof BakedModelWrapper<?> ours) {
            model.set(ours.applyTransform(context, poses, left));
        } else {
            original.call(transform, left, poses);
        }
    }
}
