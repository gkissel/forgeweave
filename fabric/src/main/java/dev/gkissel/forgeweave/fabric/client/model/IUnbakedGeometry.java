package dev.gkissel.forgeweave.fabric.client.model;

import java.util.function.Function;

import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.Material;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.ModelState;
import net.minecraft.client.resources.model.UnbakedModel;
import net.minecraft.resources.ResourceLocation;

/** The shape of a model whose file names a loader of ours. {@code BlockModelMixin} asks it in the game's place. */
public interface IUnbakedGeometry<T extends IUnbakedGeometry<T>> {
    BakedModel bake(IGeometryBakingContext context, ModelBaker baker, Function<Material, TextureAtlasSprite> spriteGetter,
            ModelState modelState, ItemOverrides overrides);

    default void resolveParents(Function<ResourceLocation, UnbakedModel> modelGetter, IGeometryBakingContext context) {}

    /** Added to {@code BlockModel}: the geometry its file named, if any, and the render type. */
    interface Holder {
        void forgeweave$geometry(IUnbakedGeometry<?> geometry);

        IUnbakedGeometry<?> forgeweave$geometry();

        void forgeweave$renderType(ResourceLocation type);

        ResourceLocation forgeweave$renderType();
    }
}
