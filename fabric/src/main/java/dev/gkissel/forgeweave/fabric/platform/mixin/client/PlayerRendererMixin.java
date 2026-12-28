package dev.gkissel.forgeweave.fabric.platform.mixin.client;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import dev.gkissel.forgeweave.fabric.client.IClientItemExtensions;

/** Asks our items how a player holds them. */
@Mixin(PlayerRenderer.class)
abstract class PlayerRendererMixin {
    @Inject(method = "getArmPose", at = @At("HEAD"), cancellable = true)
    private static void forgeweave$armPose(AbstractClientPlayer player, InteractionHand hand,
            CallbackInfoReturnable<HumanoidModel.ArmPose> info) {
        ItemStack stack = player.getItemInHand(hand);
        IClientItemExtensions extensions = IClientItemExtensions.of(stack);
        HumanoidModel.ArmPose pose = extensions == null ? null : extensions.getArmPose(player, hand, stack);
        if (pose != null) {
            info.setReturnValue(pose);
        }
    }
}
