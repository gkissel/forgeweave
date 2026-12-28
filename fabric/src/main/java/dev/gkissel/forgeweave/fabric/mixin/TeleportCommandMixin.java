package dev.gkissel.forgeweave.fabric.mixin;

import java.util.Set;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import net.minecraft.server.commands.TeleportCommand;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Relative;

import dev.gkissel.forgeweave.fabric.event.EntityTeleportEvent;
import dev.gkissel.forgeweave.fabric.event.NeoForge;

@Mixin(TeleportCommand.class)
abstract class TeleportCommandMixin {

    @WrapOperation(method = "performTeleport", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/Entity;teleportTo(Lnet/minecraft/server/level/ServerLevel;DDDLjava/util/Set;FFZ)Z"))
    private static boolean forgeweave$teleport(Entity entity, ServerLevel level, double x, double y, double z, Set<Relative> relatives,
            float yRot, float xRot, boolean resetCamera, Operation<Boolean> original, @Local(argsOnly = true, ordinal = 0) double toX,
            @Local(argsOnly = true, ordinal = 1) double toY, @Local(argsOnly = true, ordinal = 2) double toZ) {
        EntityTeleportEvent event = NeoForge.EVENT_BUS.post(new EntityTeleportEvent.TeleportCommand(entity, toX, toY, toZ));
        if (event.isCanceled()) {
            return false;
        }
        // Coordinates can be relative to the entity here, so a moved target is added as a difference.
        return original.call(entity, level, x + event.getTargetX() - toX, y + event.getTargetY() - toY,
                z + event.getTargetZ() - toZ, relatives, yRot, xRot, resetCamera);
    }
}
