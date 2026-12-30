package dev.gkissel.forgeweave.fabric.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.ProjectileDeflection;
import net.minecraft.world.phys.HitResult;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import dev.gkissel.forgeweave.fabric.event.GameHooks;
import dev.gkissel.forgeweave.fabric.event.NeoForge;
import dev.gkissel.forgeweave.fabric.event.ProjectileImpactEvent;

/** {@code ProjectileImpactEvent}. It is hooked where the hit is handled and not inside the handling, which shared code also calls. */
@Mixin(AbstractArrow.class)
abstract class AbstractArrowMixin {
    /**
     * A refused hit ends the arrow's flight for this tick, as on NeoForge. Vanilla stops looking for more
     * targets, piercing or not, when it is told the arrow was deflected, and does nothing else with that.
     */
    @WrapOperation(method = "tick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/projectile/AbstractArrow;hitTargetOrDeflectSelf(Lnet/minecraft/world/phys/HitResult;)Lnet/minecraft/world/entity/projectile/ProjectileDeflection;"))
    private ProjectileDeflection forgeweave$impact(AbstractArrow self, HitResult hit, Operation<ProjectileDeflection> original) {
        return GameHooks.passesThrough(self, hit) ? ProjectileDeflection.REVERSE : original.call(self, hit);
    }
}
