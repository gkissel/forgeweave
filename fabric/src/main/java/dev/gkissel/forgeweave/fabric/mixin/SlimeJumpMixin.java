package dev.gkissel.forgeweave.fabric.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.cubemob.AbstractCubeMob;
import net.minecraft.world.entity.monster.cubemob.MagmaCube;

import dev.gkissel.forgeweave.fabric.event.LivingEvent;
import dev.gkissel.forgeweave.fabric.event.NeoForge;

/** Slimes and magma cubes jump without calling the method every other mob jumps with. */
@Mixin({AbstractCubeMob.class, MagmaCube.class})
abstract class SlimeJumpMixin {

    @Inject(method = "jumpFromGround", at = @At("TAIL"))
    private void forgeweave$jump(CallbackInfo ci) {
        NeoForge.EVENT_BUS.post(new LivingEvent.LivingJumpEvent((LivingEntity) (Object) this));
    }
}
