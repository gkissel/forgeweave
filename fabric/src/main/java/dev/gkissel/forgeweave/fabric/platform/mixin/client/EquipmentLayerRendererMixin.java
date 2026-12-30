package dev.gkissel.forgeweave.fabric.platform.mixin.client;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import net.minecraft.client.renderer.entity.layers.EquipmentLayerRenderer;
import net.minecraft.client.resources.model.EquipmentClientInfo;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

import dev.gkissel.forgeweave.fabric.client.ClientRegistrationEvents;
import dev.gkissel.forgeweave.fabric.client.IClientItemExtensions;

/** Asks our armor for the color and the texture of each layer it wears. */
@Mixin(EquipmentLayerRenderer.class)
abstract class EquipmentLayerRendererMixin {
    private static final String RENDER_LAYERS = "renderLayers(Lnet/minecraft/client/resources/model/EquipmentClientInfo$LayerType;Lnet/minecraft/resources/ResourceKey;Lnet/minecraft/client/model/Model;Ljava/lang/Object;Lnet/minecraft/world/item/ItemStack;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;ILnet/minecraft/resources/Identifier;II)V";

    @ModifyExpressionValue(method = RENDER_LAYERS, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/entity/layers/EquipmentLayerRenderer;getColorForLayer(Lnet/minecraft/client/resources/model/EquipmentClientInfo$Layer;I)I"))
    private int forgeweave$color(int color, @Local(argsOnly = true) ItemStack stack, @Local EquipmentClientInfo.Layer layer) {
        IClientItemExtensions extensions = ClientRegistrationEvents.RegisterClientExtensionsEvent.of(stack.getItem());
        return extensions == null ? color : extensions.getArmorLayerTintColor(stack, layer, 0, color);
    }

    @ModifyExpressionValue(method = RENDER_LAYERS, at = @At(value = "INVOKE", ordinal = 0,
            target = "Ljava/util/function/Function;apply(Ljava/lang/Object;)Ljava/lang/Object;"))
    private Object forgeweave$texture(Object texture, @Local(argsOnly = true) ItemStack stack,
            @Local(argsOnly = true) EquipmentClientInfo.LayerType type, @Local EquipmentClientInfo.Layer layer) {
        IClientItemExtensions extensions = ClientRegistrationEvents.RegisterClientExtensionsEvent.of(stack.getItem());
        Identifier ours = extensions == null ? null : extensions.getArmorTexture(stack, type, layer, (Identifier) texture);
        return ours == null ? texture : ours;
    }
}
