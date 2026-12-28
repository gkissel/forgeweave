package dev.gkissel.forgeweave.fabric.client.model;

import net.minecraft.client.renderer.block.model.BlockModel;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.block.model.ItemTransforms;
import net.minecraft.client.resources.model.Material;
import net.minecraft.client.resources.model.SimpleBakedModel;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;

/** What a model file and its parents say. */
public record FileContext(BlockModel file) implements IGeometryBakingContext {
    @Override
    public Material getMaterial(String name) {
        return file.getMaterial(name);
    }

    @Override
    public ItemTransforms getTransforms() {
        return file.getTransforms();
    }

    @Nullable
    @Override
    public ResourceLocation getRenderTypeHint() {
        for (BlockModel model = file; model != null; model = model.parent) {
            ResourceLocation type = ((IUnbakedGeometry.Holder) model).forgeweave$renderType();
            if (type != null) {
                return type;
            }
        }
        return null;
    }

    SimpleBakedModel.Builder builder(ItemOverrides overrides) {
        return new SimpleBakedModel.Builder(file, overrides, true);
    }

    /** The geometry of the file or of the nearest parent that names one. */
    @Nullable
    public IUnbakedGeometry<?> geometry() {
        for (BlockModel model = file; model != null; model = model.parent) {
            IUnbakedGeometry<?> geometry = ((IUnbakedGeometry.Holder) model).forgeweave$geometry();
            if (geometry != null) {
                return geometry;
            }
        }
        return null;
    }
}
