package dev.gkissel.forgeweave.fabric.platform.mixin.client;

import java.lang.reflect.Type;

import com.google.gson.JsonDeserializationContext;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import net.minecraft.client.renderer.block.model.BlockModel;
import net.minecraft.resources.ResourceLocation;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import dev.gkissel.forgeweave.fabric.client.ClientRegistrationEvents;
import dev.gkissel.forgeweave.fabric.client.model.IGeometryLoader;
import dev.gkissel.forgeweave.fabric.client.model.IUnbakedGeometry;

/** Reads what a model file says beyond the game's own fields. */
@Mixin(BlockModel.Deserializer.class)
abstract class BlockModelDeserializerMixin {
    @Inject(method = "deserialize(Lcom/google/gson/JsonElement;Ljava/lang/reflect/Type;Lcom/google/gson/JsonDeserializationContext;)Lnet/minecraft/client/renderer/block/model/BlockModel;",
            at = @At("RETURN"))
    private void forgeweave$read(JsonElement json, Type type, JsonDeserializationContext context, CallbackInfoReturnable<BlockModel> info) {
        JsonObject file = json.getAsJsonObject();
        IUnbakedGeometry.Holder model = (IUnbakedGeometry.Holder) info.getReturnValue();
        if (file.has("render_type")) {
            model.forgeweave$renderType(ResourceLocation.tryParse(file.get("render_type").getAsString()));
        }
        if (file.has("loader") && file.get("loader").isJsonPrimitive()) {
            IGeometryLoader<?> loader = ClientRegistrationEvents.ModelEvent.RegisterGeometryLoaders.find(
                    ResourceLocation.tryParse(file.get("loader").getAsString()));
            if (loader != null) {
                model.forgeweave$geometry(loader.read(file, context));
            }
        }
    }
}
