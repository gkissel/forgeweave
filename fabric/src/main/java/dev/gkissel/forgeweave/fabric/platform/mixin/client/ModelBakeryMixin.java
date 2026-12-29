package dev.gkissel.forgeweave.fabric.platform.mixin.client;

import net.minecraft.client.resources.model.ModelBakery;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import dev.gkissel.forgeweave.fabric.client.ClientRegistrationEvents;
import dev.gkissel.forgeweave.fabric.event.EventBus;

/** Tells when every model is baked. */
@Mixin(ModelBakery.class)
abstract class ModelBakeryMixin {
    @Inject(method = "bakeModels", at = @At("TAIL"))
    private void forgeweave$baked(ModelBakery.TextureGetter textures, CallbackInfo info) {
        EventBus.INSTANCE.post(new ClientRegistrationEvents.ModelEvent.ModifyBakingResult(
                ((ModelBakery) (Object) this).getBakedTopLevelModels(), texture -> textures.get(ModelBakery.MISSING_MODEL_VARIANT, texture)));
    }
}
