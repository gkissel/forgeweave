package dev.gkissel.forgeweave.fabric.platform.mixin.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import com.mojang.blaze3d.vertex.PoseStack;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

import dev.gkissel.forgeweave.fabric.client.ClientRegistrationEvents;
import dev.gkissel.forgeweave.fabric.client.IClientItemExtensions;

/**
 * Lets an item of ours place itself in the first-person hand. The game has moved the item its own way by the
 * time it draws it, so ours starts over from where the hand was.
 */
@Mixin(ItemInHandRenderer.class)
abstract class FirstPersonHandsMixin {
    @Inject(method = "submitArmWithItem", at = @At(value = "INVOKE", ordinal = 0, shift = At.Shift.AFTER,
            target = "Lcom/mojang/blaze3d/vertex/PoseStack;pushPose()V"))
    private void forgeweave$remember(CallbackInfo info, @Local(argsOnly = true) PoseStack poses,
            @Share("start") LocalRef<PoseStack> start) {
        PoseStack copy = new PoseStack();
        copy.last().set(poses.last());
        start.set(copy);
    }

    @WrapOperation(method = "submitArmWithItem", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/ItemInHandRenderer;renderItem(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemDisplayContext;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;I)V"))
    private void forgeweave$place(ItemInHandRenderer renderer, LivingEntity holder, ItemStack stack, ItemDisplayContext context,
            PoseStack poses, SubmitNodeCollector collector, int light, Operation<Void> original, @Local(argsOnly = true) InteractionHand hand,
            @Local(argsOnly = true, ordinal = 0) float partialTick, @Local(argsOnly = true, ordinal = 2) float swing,
            @Local(argsOnly = true, ordinal = 3) float equip, @Share("start") LocalRef<PoseStack> start) {
        IClientItemExtensions extensions = ClientRegistrationEvents.RegisterClientExtensionsEvent.of(stack.getItem());
        boolean ours = false;
        if (extensions != null && holder instanceof LocalPlayer player) {
            HumanoidArm arm = hand == InteractionHand.MAIN_HAND ? player.getMainArm() : player.getMainArm().getOpposite();
            ours = extensions.applyForgeHandTransform(start.get(), player, arm, stack, partialTick, equip, swing);
        }
        original.call(renderer, holder, stack, context, ours ? start.get() : poses, collector, light);
    }
}
