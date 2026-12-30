package dev.gkissel.forgeweave.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.level.Level;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import dev.gkissel.forgeweave.combat.CalledBolt;

/** The three steps of a bolt that change blocks, asked for when it is a {@link CalledBolt}. Who it strikes is no part of them. */
@Mixin(LightningBolt.class)
abstract class LightningBoltMixin {

    @WrapOperation(method = "tick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/LightningBolt;spawnFire(I)V"))
    private void forgeweave$askForFire(LightningBolt bolt, int extra, Operation<Void> spawnFire) {
        CalledBolt.placing(bolt, () -> spawnFire.call(bolt, extra));
    }

    @WrapOperation(method = "tick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/LightningBolt;powerLightningRod()V"))
    private void forgeweave$askForRod(LightningBolt bolt, Operation<Void> powerRod) {
        CalledBolt.placing(bolt, () -> powerRod.call(bolt));
    }

    @WrapOperation(method = "tick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/LightningBolt;clearCopperOnLightningStrike(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;)V"))
    private void forgeweave$askForCopper(Level level, BlockPos struck, Operation<Void> clearCopper) {
        CalledBolt.placing((LightningBolt) (Object) this, () -> clearCopper.call(level, struck));
    }
}
