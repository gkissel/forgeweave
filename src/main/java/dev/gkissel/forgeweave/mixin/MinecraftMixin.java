package dev.gkissel.forgeweave.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import dev.gkissel.forgeweave.tool.ReplacedGear;

/** The attack key with a spear that {@link ReplacedGear} blocks hits and mines like an empty hand, not like a spear. */
@Mixin(Minecraft.class)
abstract class MinecraftMixin {
    @WrapOperation(method = {"startAttack", "continueAttack"}, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/player/LocalPlayer;getItemInHand(Lnet/minecraft/world/InteractionHand;)Lnet/minecraft/world/item/ItemStack;"))
    private ItemStack forgeweave$attackByHand(LocalPlayer player, InteractionHand hand, Operation<ItemStack> original) {
        return ReplacedGear.usable(player, original.call(player, hand));
    }
}
