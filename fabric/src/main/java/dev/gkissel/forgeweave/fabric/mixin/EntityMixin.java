package dev.gkissel.forgeweave.fabric.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;

import dev.gkissel.forgeweave.fabric.event.EntityEvent;
import dev.gkissel.forgeweave.fabric.event.NeoForge;

/** The end of an entity's constructor, and what it bounces off. */
@Mixin(Entity.class)
abstract class EntityMixin {

    @Inject(method = "<init>", at = @At("TAIL"))
    private void forgeweave$constructed(EntityType<?> type, Level level, CallbackInfo ci) {
        NeoForge.EVENT_BUS.post(new EntityEvent.EntityConstructing((Entity) (Object) this));
    }
}
