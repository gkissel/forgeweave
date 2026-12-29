package dev.gkissel.forgeweave.fabric.platform.mixin.client;

import java.util.HashMap;
import java.util.concurrent.CompletableFuture;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import net.minecraft.client.renderer.texture.SpriteLoader;
import net.minecraft.client.resources.model.ModelBakery;
import net.minecraft.client.resources.model.ModelManager;

import dev.gkissel.forgeweave.fabric.client.ClientRegistrationEvents;
import dev.gkissel.forgeweave.fabric.event.EventBus;

/** Tells when every model is made, before anything uses them. What other mods change through Fabric API is done by then. */
@Mixin(ModelManager.class)
abstract class ModelManagerMixin {
    @ModifyExpressionValue(method = "loadModels", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/resources/model/ModelBakery;bakeModels(Lnet/minecraft/client/resources/model/sprite/MaterialBaker;Ljava/util/concurrent/Executor;)Ljava/util/concurrent/CompletableFuture;"))
    private static CompletableFuture<ModelBakery.BakingResult> forgeweave$baked(CompletableFuture<ModelBakery.BakingResult> baked,
            @Local(argsOnly = true, ordinal = 0) SpriteLoader.Preparations blocks) {
        return baked.thenApply(models -> {
            var event = new ClientRegistrationEvents.ModelEvent.ModifyBakingResult(new ModelBakery.BakingResult(models.missingModels(),
                    new HashMap<>(models.blockStateModels()), models.itemStackModels(), models.itemProperties()), blocks);
            return EventBus.INSTANCE.post(event).getBakingResult();
        });
    }
}
