package dev.gkissel.forgeweave.fabric.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import net.minecraft.world.entity.projectile.FireworkRocketEntity;
import net.minecraft.world.entity.projectile.ProjectileDeflection;
import net.minecraft.world.phys.HitResult;

import dev.gkissel.forgeweave.fabric.event.GameHooks;

/** {@code ProjectileImpactEvent}. It is hooked where the hit is handled and not inside the handling, which shared code also calls. */
@Mixin(FireworkRocketEntity.class)
abstract class FireworkRocketEntityMixin {

    @WrapOperation(method = "tick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/projectile/FireworkRocketEntity;hitTargetOrDeflectSelf(Lnet/minecraft/world/phys/HitResult;)Lnet/minecraft/world/entity/projectile/ProjectileDeflection;"))
    private ProjectileDeflection forgeweave$impact(FireworkRocketEntity self, HitResult hit, Operation<ProjectileDeflection> original) {
        return GameHooks.passesThrough(self, hit) ? ProjectileDeflection.NONE : original.call(self, hit);
    }
}
