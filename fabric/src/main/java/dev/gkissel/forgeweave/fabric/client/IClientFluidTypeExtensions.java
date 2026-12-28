package dev.gkissel.forgeweave.fabric.client;

import net.fabricmc.fabric.api.client.render.fluid.v1.FluidRenderHandler;
import net.fabricmc.fabric.api.client.render.fluid.v1.FluidRenderHandlerRegistry;
import net.fabricmc.fabric.api.transfer.v1.client.fluid.FluidVariantRendering;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.material.Fluid;

import dev.gkissel.forgeweave.fabric.transfer.FluidStack;

/** How a fluid looks. */
public interface IClientFluidTypeExtensions {
    ResourceLocation getStillTexture();

    ResourceLocation getFlowingTexture();

    int getTintColor();

    default ResourceLocation getStillTexture(FluidStack stack) {
        return getStillTexture();
    }

    default ResourceLocation getFlowingTexture(FluidStack stack) {
        return getFlowingTexture();
    }

    default int getTintColor(FluidStack stack) {
        return getTintColor();
    }

    /** The answer for any mod's fluid, from what Fabric knows about it. */
    static IClientFluidTypeExtensions of(Fluid fluid) {
        return new Registered(FluidVariant.of(fluid));
    }

    /** A fluid as it is registered with Fabric. */
    record Registered(FluidVariant fluid) implements IClientFluidTypeExtensions {
        private ResourceLocation texture(int index) {
            TextureAtlasSprite[] sprites = FluidVariantRendering.getSprites(fluid);
            return sprites == null || sprites[index] == null ? MissingTextureAtlasSprite.getLocation() : sprites[index].contents().name();
        }

        @Override
        public ResourceLocation getStillTexture() {
            return texture(0);
        }

        @Override
        public ResourceLocation getFlowingTexture() {
            return texture(1);
        }

        @Override
        public int getTintColor() {
            FluidRenderHandler handler = FluidRenderHandlerRegistry.INSTANCE.get(fluid.getFluid());
            return handler == null ? -1 : 0xFF000000 | handler.getFluidColor(null, null, fluid.getFluid().defaultFluidState());
        }

        @Override
        public int getTintColor(FluidStack stack) {
            return FluidVariantRendering.getColor(FluidVariant.of(fluid.getFluid(), stack.getComponentsPatch()));
        }
    }
}
