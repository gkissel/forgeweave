package dev.gkissel.forgeweave.fabric.mixin;

import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

import net.minecraft.world.entity.EntityReference;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

import dev.gkissel.forgeweave.fabric.event.GameHooks;

/** The dragon pays out its experience in its own way, in a dozen parts. */
@Mixin(EnderDragon.class)
abstract class EnderDragonMixin extends LivingEntity {

    private EnderDragonMixin(EntityType<? extends LivingEntity> type, Level level) {
        super(type, level);
    }

    @ModifyArg(method = "tickDeath", index = 2, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/ExperienceOrb;award(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/phys/Vec3;I)V"))
    private int forgeweave$experience(int experience) {
        return GameHooks.experience(this, lastHurtByPlayer, experience);
    }
}
