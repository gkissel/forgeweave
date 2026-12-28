package dev.gkissel.forgeweave.fabric.platform.mixin.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalIntRef;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.ItemStack;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import dev.gkissel.forgeweave.fabric.client.IClientItemExtensions;

/** Asks our armor for the model it is worn in and for the color and the texture of each of its layers. */
@Mixin(HumanoidArmorLayer.class)
abstract class HumanoidArmorLayerMixin<T extends LivingEntity, M extends HumanoidModel<T>, A extends HumanoidModel<T>> {
    /** What the walk and the look of the wearer are, for a model that wants the last word on its pose. */
    @Unique
    private final float[] forgeweave$walk = new float[6];

    @Shadow
    protected abstract boolean usesInnerModel(EquipmentSlot slot);

    @Inject(method = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/world/entity/LivingEntity;FFFFFF)V",
            at = @At("HEAD"))
    private void forgeweave$noteWalk(PoseStack poses, MultiBufferSource buffers, int light, T wearer, float limbSwing,
            float limbSwingAmount, float partialTick, float age, float headYaw, float headPitch, CallbackInfo info) {
        forgeweave$walk[0] = limbSwing;
        forgeweave$walk[1] = limbSwingAmount;
        forgeweave$walk[2] = partialTick;
        forgeweave$walk[3] = age;
        forgeweave$walk[4] = headYaw;
        forgeweave$walk[5] = headPitch;
    }

    /** After the game has posed its own model and chosen its visible parts, which ours takes over. */
    @WrapOperation(method = "renderArmorPiece", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/entity/layers/HumanoidArmorLayer;setPartVisibility(Lnet/minecraft/client/model/HumanoidModel;Lnet/minecraft/world/entity/EquipmentSlot;)V"))
    @SuppressWarnings("unchecked")
    private void forgeweave$model(HumanoidArmorLayer<T, M, A> self, HumanoidModel<?> model, EquipmentSlot slot, Operation<Void> original,
            @Local(argsOnly = true) T wearer, @Share("model") LocalRef<HumanoidModel<?>> shared) {
        original.call(self, model, slot);
        ItemStack stack = wearer.getItemBySlot(slot);
        IClientItemExtensions extensions = IClientItemExtensions.of(stack);
        if (extensions == null) {
            return;
        }
        HumanoidModel<?> own = extensions.getHumanoidArmorModel(wearer, stack, slot, model);
        if (own != model) {
            ((HumanoidModel<T>) model).copyPropertiesTo((HumanoidModel<T>) own);
            own.head.visible = model.head.visible;
            own.hat.visible = model.hat.visible;
            own.body.visible = model.body.visible;
            own.rightArm.visible = model.rightArm.visible;
            own.leftArm.visible = model.leftArm.visible;
            own.rightLeg.visible = model.rightLeg.visible;
            own.leftLeg.visible = model.leftLeg.visible;
            shared.set(own);
        }
        extensions.setupModelAnimations(wearer, stack, slot, own, forgeweave$walk[0], forgeweave$walk[1], forgeweave$walk[2],
                forgeweave$walk[3], forgeweave$walk[4], forgeweave$walk[5]);
    }

    @WrapOperation(method = "renderArmorPiece", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/entity/layers/HumanoidArmorLayer;renderModel(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/client/model/HumanoidModel;ILnet/minecraft/resources/ResourceLocation;)V"))
    private void forgeweave$layer(HumanoidArmorLayer<T, M, A> self, PoseStack poses, MultiBufferSource buffers, int light,
            HumanoidModel<?> model, int color, ResourceLocation texture, Operation<Void> original, @Local(argsOnly = true) T wearer,
            @Local(argsOnly = true) EquipmentSlot slot, @Local ItemStack stack, @Local ArmorMaterial.Layer layer,
            @Share("model") LocalRef<HumanoidModel<?>> shared, @Share("index") LocalIntRef index) {
        IClientItemExtensions extensions = IClientItemExtensions.of(stack);
        if (extensions != null) {
            color = extensions.getArmorLayerTintColor(stack, wearer, layer, index.get(), color);
            index.set(index.get() + 1);
            ResourceLocation own = stack.getItem().getArmorTexture(stack, wearer, slot, layer, usesInnerModel(slot));
            texture = own == null ? texture : own;
            if (color == 0) {
                return;
            }
        }
        original.call(self, poses, buffers, light, shared.get() == null ? model : shared.get(), color, texture);
    }

    @WrapOperation(method = "renderArmorPiece", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/entity/layers/HumanoidArmorLayer;renderTrim(Lnet/minecraft/core/Holder;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/world/item/armortrim/ArmorTrim;Lnet/minecraft/client/model/HumanoidModel;Z)V"))
    private void forgeweave$trim(HumanoidArmorLayer<T, M, A> self, net.minecraft.core.Holder<ArmorMaterial> material, PoseStack poses,
            MultiBufferSource buffers, int light, net.minecraft.world.item.armortrim.ArmorTrim trim, HumanoidModel<?> model,
            boolean inner, Operation<Void> original, @Share("model") LocalRef<HumanoidModel<?>> shared) {
        original.call(self, material, poses, buffers, light, trim, shared.get() == null ? model : shared.get(), inner);
    }

    @WrapOperation(method = "renderArmorPiece", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/entity/layers/HumanoidArmorLayer;renderGlint(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/client/model/HumanoidModel;)V"))
    private void forgeweave$glint(HumanoidArmorLayer<T, M, A> self, PoseStack poses, MultiBufferSource buffers, int light,
            HumanoidModel<?> model, Operation<Void> original, @Share("model") LocalRef<HumanoidModel<?>> shared) {
        original.call(self, poses, buffers, light, shared.get() == null ? model : shared.get());
    }
}
