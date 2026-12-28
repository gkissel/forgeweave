package dev.gkissel.forgeweave.fabric.mixin;

import java.util.Set;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import net.minecraft.server.commands.SpreadPlayersCommand;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Relative;

import dev.gkissel.forgeweave.fabric.event.EntityTeleportEvent;
import dev.gkissel.forgeweave.fabric.event.NeoForge;

@Mixin(SpreadPlayersCommand.class)
abstract class SpreadPlayersCommandMixin {

    @WrapOperation(method = "setPlayerPositions", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/Entity;teleportTo(Lnet/minecraft/server/level/ServerLevel;DDDLjava/util/Set;FFZ)Z"))
    private static boolean forgeweave$teleport(Entity entity, ServerLevel level, double x, double y, double z, Set<Relative> relatives,
            float yRot, float xRot, boolean resetCamera, Operation<Boolean> original) {
        EntityTeleportEvent event = NeoForge.EVENT_BUS.post(new EntityTeleportEvent.SpreadPlayersCommand(entity, x, y, z));
        return !event.isCanceled() && original.call(entity, level, event.getTargetX(), event.getTargetY(), event.getTargetZ(),
                relatives, yRot, xRot, resetCamera);
    }
}
