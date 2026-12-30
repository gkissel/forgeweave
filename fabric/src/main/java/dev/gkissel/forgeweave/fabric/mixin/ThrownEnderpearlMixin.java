package dev.gkissel.forgeweave.fabric.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrownEnderpearl;
import net.minecraft.world.phys.Vec3;

import dev.gkissel.forgeweave.fabric.event.EntityTeleportEvent;
import dev.gkissel.forgeweave.fabric.event.NeoForge;

@Mixin(ThrownEnderpearl.class)
abstract class ThrownEnderpearlMixin {

    /** The last thing vanilla asks before it teleports a player. A pearl that is refused is still used up. */
    @ModifyExpressionValue(method = "onHit", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/network/ServerGamePacketListenerImpl;isAcceptingMessages()Z"))
    private boolean forgeweave$teleport(boolean connected, @Local(name = "owner") Entity owner, @Local(name = "teleportPos") Vec3 to) {
        return connected && !NeoForge.EVENT_BUS.post(new EntityTeleportEvent.EnderPearl(owner, to.x, to.y, to.z)).isCanceled();
    }
}
