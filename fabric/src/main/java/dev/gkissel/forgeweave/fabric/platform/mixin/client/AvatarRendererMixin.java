package dev.gkissel.forgeweave.fabric.platform.mixin.client;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.client.entity.ClientAvatarEntity;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Avatar;
import net.minecraft.world.item.ItemStack;

import dev.gkissel.forgeweave.fabric.client.AvatarRenderStateModifier;
import dev.gkissel.forgeweave.fabric.client.ClientRegistrationEvents;
import dev.gkissel.forgeweave.fabric.client.IClientItemExtensions;

/** Asks our items how a player holds them, and tilts a swimmer in our fluids as in water. */
@Mixin(AvatarRenderer.class)
abstract class AvatarRendererMixin<T extends Avatar & ClientAvatarEntity> {
    @Inject(method = "getArmPose(Lnet/minecraft/world/entity/Avatar;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/InteractionHand;)Lnet/minecraft/client/model/HumanoidModel$ArmPose;",
            at = @At("HEAD"), cancellable = true)
    private static void forgeweave$armPose(Avatar avatar, ItemStack stack, InteractionHand hand,
            CallbackInfoReturnable<HumanoidModel.ArmPose> info) {
        IClientItemExtensions extensions = ClientRegistrationEvents.RegisterClientExtensionsEvent.of(stack.getItem());
        HumanoidModel.ArmPose pose = extensions == null ? null : extensions.getArmPose(avatar, hand, stack);
        if (pose != null) {
            info.setReturnValue(pose);
        }
    }

    @Inject(method = "extractRenderState(Lnet/minecraft/world/entity/Avatar;Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;F)V",
            at = @At("RETURN"))
    private void forgeweave$modify(T avatar, AvatarRenderState state, float partialTick, CallbackInfo info) {
        state.isInWater |= avatar.isInSwimmableLiquid(); // a swimmer points where they look
        AvatarRenderStateModifier.run(avatar, state);
    }
}
