package dev.gkissel.forgeweave.fabric.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.camel.Camel;
import net.minecraft.world.entity.animal.equine.AbstractHorse;
import net.minecraft.world.phys.Vec3;

import dev.gkissel.forgeweave.fabric.event.LivingEvent;
import dev.gkissel.forgeweave.fabric.event.NeoForge;

/** A jump the rider asked for. */
@Mixin({AbstractHorse.class, Camel.class})
abstract class MountJumpMixin {

    @Inject(method = "executeRidersJump", at = @At("TAIL"))
    private void forgeweave$jump(float amount, Vec3 input, CallbackInfo ci) {
        NeoForge.EVENT_BUS.post(new LivingEvent.LivingJumpEvent((LivingEntity) (Object) this));
    }
}
