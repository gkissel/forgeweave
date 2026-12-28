package dev.gkissel.forgeweave.fabric.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import net.minecraft.world.entity.projectile.ProjectileDeflection;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.phys.HitResult;

import dev.gkissel.forgeweave.fabric.event.GameHooks;

/** {@code ProjectileImpactEvent}. It is hooked where the hit is handled and not inside the handling, which shared code also calls. */
@Mixin(AbstractArrow.class)
abstract class AbstractArrowMixin {

    @WrapOperation(method = "stepMoveAndHit", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/projectile/arrow/AbstractArrow;hitTargetOrDeflectSelf(Lnet/minecraft/world/phys/HitResult;)Lnet/minecraft/world/entity/projectile/ProjectileDeflection;"))
    private ProjectileDeflection forgeweave$impactBlock(AbstractArrow self, HitResult hit, Operation<ProjectileDeflection> original) {
        return GameHooks.passesThrough(self, hit) ? ProjectileDeflection.NONE : original.call(self, hit);
    }

    /**
     * A refused hit ends the arrow's flight for this tick, as on NeoForge. Vanilla stops looking for more
     * targets, piercing or not, when it is told the arrow was deflected, and does nothing else with that.
     */
    @WrapOperation(method = "hitTargetsOrDeflectSelf", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/projectile/arrow/AbstractArrow;hitTargetOrDeflectSelf(Lnet/minecraft/world/phys/HitResult;)Lnet/minecraft/world/entity/projectile/ProjectileDeflection;"))
    private ProjectileDeflection forgeweave$impactEntity(AbstractArrow self, HitResult hit, Operation<ProjectileDeflection> original) {
        return GameHooks.passesThrough(self, hit) ? ProjectileDeflection.REVERSE : original.call(self, hit);
    }
}
