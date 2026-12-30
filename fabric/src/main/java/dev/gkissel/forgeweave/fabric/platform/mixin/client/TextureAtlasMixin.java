package dev.gkissel.forgeweave.fabric.platform.mixin.client;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.client.renderer.texture.TextureAtlas;

import dev.gkissel.forgeweave.fabric.client.ClientRegistrationEvents;
import dev.gkissel.forgeweave.fabric.event.EventBus;

/** Tells when an atlas is on the graphics card, with its animations made. */
@Mixin(TextureAtlas.class)
abstract class TextureAtlasMixin {
    @Inject(method = "upload", at = @At("TAIL"))
    private void forgeweave$uploaded(CallbackInfo info) {
        EventBus.INSTANCE.post(new ClientRegistrationEvents.TextureAtlasStitchedEvent((TextureAtlas) (Object) this));
    }
}
