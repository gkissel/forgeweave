package dev.gkissel.forgeweave.fabric.platform.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.world.entity.Entity;
import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.CompoundTag;

import dev.gkissel.forgeweave.fabric.attachment.EntityData;

/** Gives every entity its {@link EntityData}, saved and loaded with it. */
@Mixin(Entity.class)
abstract class EntityMixin implements EntityData.Holder {
    @Shadow
    public abstract RegistryAccess registryAccess();

    @Unique
    private EntityData forgeweave$data;

    @Override
    public EntityData forgeweave$data() {
        if (forgeweave$data == null) {
            forgeweave$data = new EntityData();
        }
        return forgeweave$data;
    }

    @Inject(method = "saveWithoutId", at = @At("RETURN"))
    private void forgeweave$save(CompoundTag output, CallbackInfoReturnable<CompoundTag> info) {
        if (forgeweave$data != null) {
            forgeweave$data.save(output, registryAccess());
        }
    }

    @Inject(method = "load", at = @At("RETURN"))
    private void forgeweave$load(CompoundTag input, CallbackInfo info) {
        forgeweave$data().load(input, registryAccess());
    }
}
