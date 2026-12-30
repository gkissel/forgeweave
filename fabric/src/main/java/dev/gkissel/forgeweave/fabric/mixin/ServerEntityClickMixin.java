package dev.gkissel.forgeweave.fabric.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import dev.gkissel.forgeweave.fabric.event.GameHooks;

/** The server's half of a click on a place on an entity, inside the check that the entity is near enough. */
@Mixin(targets = "net.minecraft.server.network.ServerGamePacketListenerImpl$1")
abstract class ServerEntityClickMixin {
    @WrapOperation(method = "method_33898", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;interactAt(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/InteractionHand;)Lnet/minecraft/world/InteractionResult;"))
    private static InteractionResult forgeweave$clickEntityAt(Entity target, Player player, Vec3 where, InteractionHand hand,
            Operation<InteractionResult> original) {
        return GameHooks.clickEntityAt(player, target, hand, () -> original.call(target, player, where, hand));
    }
}
