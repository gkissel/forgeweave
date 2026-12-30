package dev.gkissel.forgeweave.fabric.platform.mixin.client;

import java.util.function.Function;

import net.minecraft.client.renderer.block.model.BlockModel;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.Material;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.ModelState;
import net.minecraft.client.resources.model.UnbakedModel;
import net.minecraft.resources.ResourceLocation;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import dev.gkissel.forgeweave.fabric.client.model.FileContext;
import dev.gkissel.forgeweave.fabric.client.model.IUnbakedGeometry;

import javax.annotation.Nullable;

/** Bakes the geometry of a model file that names one of our loaders, or whose parent does. */
@Mixin(BlockModel.class)
abstract class BlockModelMixin implements IUnbakedGeometry.Holder {
    @Unique
    @Nullable
    private IUnbakedGeometry<?> forgeweave$geometry;
    @Unique
    @Nullable
    private ResourceLocation forgeweave$renderType;

    @Shadow
    protected abstract ItemOverrides getItemOverrides(ModelBaker baker, BlockModel model);

    @Override
    public void forgeweave$geometry(IUnbakedGeometry<?> geometry) {
        forgeweave$geometry = geometry;
    }

    @Override
    public IUnbakedGeometry<?> forgeweave$geometry() {
        return forgeweave$geometry;
    }

    @Override
    public void forgeweave$renderType(ResourceLocation type) {
        forgeweave$renderType = type;
    }

    @Override
    public ResourceLocation forgeweave$renderType() {
        return forgeweave$renderType;
    }

    @Inject(method = "resolveParents", at = @At("TAIL"))
    private void forgeweave$resolveParents(Function<ResourceLocation, UnbakedModel> models, CallbackInfo info) {
        if (forgeweave$geometry != null) {
            forgeweave$geometry.resolveParents(models, new FileContext((BlockModel) (Object) this));
        }
    }

    @Inject(method = "bake(Lnet/minecraft/client/resources/model/ModelBaker;Lnet/minecraft/client/renderer/block/model/BlockModel;Ljava/util/function/Function;Lnet/minecraft/client/resources/model/ModelState;Z)Lnet/minecraft/client/resources/model/BakedModel;",
            at = @At("HEAD"), cancellable = true)
    private void forgeweave$bake(ModelBaker baker, BlockModel model, Function<Material, TextureAtlasSprite> sprites, ModelState state,
            boolean guiLight, CallbackInfoReturnable<BakedModel> info) {
        FileContext context = new FileContext((BlockModel) (Object) this);
        IUnbakedGeometry<?> geometry = context.geometry();
        if (geometry != null) {
            info.setReturnValue(geometry.bake(context, baker, sprites, state, getItemOverrides(baker, model)));
        }
    }
}
