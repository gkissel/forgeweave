package dev.gkissel.forgeweave.fabric.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;

import net.minecraft.world.entity.monster.EnderMan;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import dev.gkissel.forgeweave.fabric.event.EntityTeleportEvent;
import dev.gkissel.forgeweave.fabric.event.NeoForge;
import dev.gkissel.forgeweave.fabric.item.ItemHooks;

@Mixin(EnderMan.class)
abstract class EnderManMixin {
    @WrapOperation(method = "isLookingAtMe", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ItemStack;is(Lnet/minecraft/world/item/Item;)Z"))
    private boolean forgeweave$mask(ItemStack worn, Item pumpkin, Operation<Boolean> original, @Local(argsOnly = true) Player player) {
        return original.call(worn, pumpkin) || ItemHooks.answers(worn) && worn.getItem().isEnderMask(worn, player, (EnderMan) (Object) this);
    }

    @WrapOperation(method = "teleport(DDD)Z", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/monster/EnderMan;randomTeleport(DDDZ)Z"))
    private boolean forgeweave$teleport(EnderMan self, double x, double y, double z, boolean effects, Operation<Boolean> original) {
        EntityTeleportEvent event = NeoForge.EVENT_BUS.post(new EntityTeleportEvent.EnderEntity(self, x, y, z));
        return !event.isCanceled() && original.call(self, event.getTargetX(), event.getTargetY(), event.getTargetZ(), effects);
    }
}
