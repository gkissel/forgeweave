package dev.gkissel.forgeweave.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.item.ItemStack;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import dev.gkissel.forgeweave.tool.ReplacedGear;

/** The server's side of a hit: reach, charge and whether the weapon stabs instead are those of an empty hand. */
@Mixin(ServerGamePacketListenerImpl.class)
abstract class ServerGamePacketListenerImplMixin {
    @WrapOperation(method = "handleAttack", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerPlayer;getMainHandItem()Lnet/minecraft/world/item/ItemStack;"))
    private ItemStack forgeweave$hitByHand(ServerPlayer player, Operation<ItemStack> original) {
        return ReplacedGear.usable(player, original.call(player));
    }
}
