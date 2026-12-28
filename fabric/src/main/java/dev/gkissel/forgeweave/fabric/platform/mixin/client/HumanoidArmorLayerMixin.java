package dev.gkissel.forgeweave.fabric.platform.mixin.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.layers.EquipmentLayerRenderer;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.client.resources.model.EquipmentClientInfo;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.ItemStack;

import dev.gkissel.forgeweave.fabric.client.ClientRegistrationEvents;
import dev.gkissel.forgeweave.fabric.client.IClientItemExtensions;

/** Asks our armor for the model it is worn in. */
@Mixin(HumanoidArmorLayer.class)
abstract class HumanoidArmorLayerMixin {
    @WrapOperation(method = "renderArmorPiece", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/entity/layers/EquipmentLayerRenderer;renderLayers(Lnet/minecraft/client/resources/model/EquipmentClientInfo$LayerType;Lnet/minecraft/resources/ResourceKey;Lnet/minecraft/client/model/Model;Ljava/lang/Object;Lnet/minecraft/world/item/ItemStack;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;II)I"))
    private int forgeweave$model(EquipmentLayerRenderer renderer, EquipmentClientInfo.LayerType type, ResourceKey<?> asset,
            Model<?> model, Object state, ItemStack stack, PoseStack poses, SubmitNodeCollector collector, int light, int outline,
            Operation<Integer> original) {
        IClientItemExtensions extensions = ClientRegistrationEvents.RegisterClientExtensionsEvent.of(stack.getItem());
        return original.call(renderer, type, asset,
                extensions == null ? model : extensions.getGenericArmorModel(stack, type, model), state, stack, poses, collector,
                light, outline);
    }
}
