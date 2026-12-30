package dev.gkissel.forgeweave.fabric.platform.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

import dev.gkissel.forgeweave.fabric.attachment.EntityData;

/** Gives every entity its {@link EntityData}, saved and loaded with it. */
@Mixin(Entity.class)
abstract class EntityMixin implements EntityData.Holder {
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
    private void forgeweave$save(ValueOutput output, CallbackInfo info) {
        if (forgeweave$data != null) {
            forgeweave$data.save(output);
        }
    }

    @Inject(method = "load", at = @At("RETURN"))
    private void forgeweave$load(ValueInput input, CallbackInfo info) {
        forgeweave$data().load(input);
    }
}
