package dev.gkissel.forgeweave.fabric.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.EnderMan;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;

import dev.gkissel.forgeweave.fabric.event.EnderManAngerEvent;
import dev.gkissel.forgeweave.fabric.event.EntityTeleportEvent;
import dev.gkissel.forgeweave.fabric.event.NeoForge;
import dev.gkissel.forgeweave.fabric.event.TeleportHolder;
import dev.gkissel.forgeweave.fabric.item.ItemHooks;

@Mixin(EnderMan.class)
abstract class EnderManMixin {

    /** Past the check for a pumpkin on the player's head. */
    @Inject(method = "isBeingStaredBy", cancellable = true, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/monster/EnderMan;isLookingAtMe(Lnet/minecraft/world/entity/LivingEntity;DZZ[D)Z"))
    private void forgeweave$staredAt(Player player, CallbackInfoReturnable<Boolean> cir) {
        ItemStack helmet = player.getItemBySlot(EquipmentSlot.HEAD);
        if (ItemHooks.answers(helmet) && helmet.getItem().isGazeDisguise(helmet, player, (EnderMan) (Object) this)) {
            cir.setReturnValue(false);
            return;
        }
        if (NeoForge.EVENT_BUS.post(new EnderManAngerEvent((EnderMan) (Object) this, player)).isCanceled()) {
            cir.setReturnValue(false);
        }
    }

    @WrapMethod(method = "teleport(DDD)Z")
    private boolean forgeweave$teleport(double x, double y, double z, Operation<Boolean> original) {
        TeleportHolder self = (TeleportHolder) this;
        self.forgeweave$teleport(EntityTeleportEvent.EnderEntity::new);
        try {
            return original.call(x, y, z);
        } finally {
            self.forgeweave$teleport(null);
        }
    }
}
