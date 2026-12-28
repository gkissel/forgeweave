package dev.gkissel.forgeweave.fabric.client.model;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

import com.google.common.base.Suppliers;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import org.joml.Matrix4fc;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.jspecify.annotations.Nullable;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.block.FluidModel;
import net.minecraft.client.renderer.block.dispatch.BlockModelRotation;
import net.minecraft.client.renderer.item.CuboidItemModelWrapper;
import net.minecraft.client.renderer.item.ItemModel;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.item.ModelRenderProperties;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.cuboid.CuboidFace;
import net.minecraft.client.resources.model.cuboid.FaceBakery;
import net.minecraft.client.resources.model.cuboid.ItemTransforms;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.geometry.ItemQuads;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.ItemOwner;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;

import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariantAttributes;

import com.mojang.math.Quadrant;
import com.mojang.math.Transparency;

import dev.gkissel.forgeweave.Forgeweave;

/**
 * {@code {"type": "forgeweave:masked_fluid", "fluid": "forgeweave:iron", "mask": "forgeweave:item/mask/bucket_fluid"}}:
 * a fluid's still texture, in its color, wherever the mask is opaque. The buckets put it over vanilla's
 * empty bucket, where the NeoForge build uses NeoForge's fluid container model.
 */
public final class MaskedFluidItemModel implements ItemModel {
    public static final Identifier ID = Identifier.fromNamespaceAndPath(Forgeweave.MODID, "masked_fluid");

    /** Just outside an item's own faces, which are at 7.51 and 8.49, so the fluid does not flicker with them. */
    private static final float BACK = 7.49F;
    private static final float FRONT = 8.51F;

    private final Fluid fluid;
    private final Material.Baked mask;
    private final ModelBaker baker;
    private final ItemTransforms transforms;
    private final Matrix4fc transformation;

    /** Baked on first use: the fluid models are ready only after every item model has been baked. */
    private final Supplier<Layer> layer = Suppliers.memoize(this::bakeLayer);

    private MaskedFluidItemModel(Fluid fluid, Material.Baked mask, ModelBaker baker, ItemTransforms transforms,
            Matrix4fc transformation) {
        this.fluid = fluid;
        this.mask = mask;
        this.baker = baker;
        this.transforms = transforms;
        this.transformation = transformation;
    }

    private record Layer(ItemQuads quads, Supplier<Vector3fc[]> extents, int tint, ModelRenderProperties properties,
            boolean animated) {}

    private Layer bakeLayer() {
        FluidModel model = Minecraft.getInstance().getModelManager().getFluidStateModelSet().get(fluid.defaultFluidState());
        Material.Baked still = model.stillMaterial();
        int light = FluidVariantAttributes.getLuminance(FluidVariant.of(fluid));
        // Opaque whatever the texture says, as NeoForge's model does by default.
        BakedQuad.MaterialInfo material = baker.interner().materialInfo(BakedQuad.MaterialInfo.of(
                still, Transparency.NONE, 0, light > 0 ? Direction.UP : null, light > 0 ? 15 : 0));
        List<BakedQuad> quads = new ArrayList<>();
        SpriteContents pixels = mask.sprite().contents();
        for (int y = 0; y < pixels.height(); y++) {
            int start = -1;
            for (int x = 0; x <= pixels.width(); x++) {
                boolean opaque = x < pixels.width() && !pixels.isTransparent(0, x, y);
                if (opaque && start < 0) {
                    start = x;
                } else if (!opaque && start >= 0) {
                    addRun(quads, material, 16F * start / pixels.width(), 16F * x / pixels.width(),
                            16F * y / pixels.height(), 16F * (y + 1) / pixels.height());
                    start = -1;
                }
            }
        }
        int tint = model.tintSource() == null ? -1
                : model.tintSource().color(fluid.defaultFluidState().createLegacyBlock());
        return new Layer(ItemQuads.split(quads), Suppliers.memoize(() -> CuboidItemModelWrapper.computeExtents(quads)),
                tint, new ModelRenderProperties(false, still, transforms), still.sprite().contents().isAnimated());
    }

    /** One row of opaque mask pixels, front and back. A model's y points up and a texture's points down. */
    private void addRun(List<BakedQuad> quads, BakedQuad.MaterialInfo material, float left, float right, float top, float bottom) {
        Vector3f from = new Vector3f(left, 16 - bottom, BACK);
        Vector3f to = new Vector3f(right, 16 - top, FRONT);
        quads.add(FaceBakery.bakeQuad(baker.interner(), from, to, new CuboidFace.UVs(left, top, right, bottom),
                Quadrant.R0, material, Direction.SOUTH, BlockModelRotation.IDENTITY, null));
        quads.add(FaceBakery.bakeQuad(baker.interner(), from, to, new CuboidFace.UVs(right, top, left, bottom),
                Quadrant.R0, material, Direction.NORTH, BlockModelRotation.IDENTITY, null));
    }

    @Override
    public void update(ItemStackRenderState output, ItemStack item, ItemModelResolver resolver,
            ItemDisplayContext displayContext, @Nullable ClientLevel level, @Nullable ItemOwner owner, int seed) {
        Layer baked = layer.get();
        output.appendModelIdentityElement(this);
        ItemStackRenderState.LayerRenderState state = output.newLayer();
        if (item.hasFoil()) {
            state.setFoilType(ItemStackRenderState.FoilType.STANDARD);
            output.setAnimated();
            output.appendModelIdentityElement(ItemStackRenderState.FoilType.STANDARD);
        }
        state.tintLayers().add(baked.tint());
        state.setExtents(baked.extents());
        state.setLocalTransform(transformation);
        baked.properties().applyToLayer(state, displayContext);
        state.setQuads(baked.quads());
        if (baked.animated()) {
            output.setAnimated();
        }
    }

    public record Unbaked(Fluid fluid, Material mask) implements ItemModel.Unbaked {
        private static final Identifier GENERATED = Identifier.withDefaultNamespace("item/generated");

        public static final MapCodec<Unbaked> MAP_CODEC = RecordCodecBuilder.mapCodec(instance -> instance
                .group(BuiltInRegistries.FLUID.byNameCodec().fieldOf("fluid").forGetter(Unbaked::fluid),
                        Material.CODEC.fieldOf("mask").forGetter(Unbaked::mask))
                .apply(instance, Unbaked::new));

        @Override
        public void resolveDependencies(Resolver resolver) {
            resolver.markDependency(GENERATED);
        }

        @Override
        public ItemModel bake(BakingContext context, Matrix4fc transformation) {
            ModelBaker baker = context.blockModelBaker();
            Material.Baked baked = baker.materials().get(mask, () -> "masked fluid " + BuiltInRegistries.FLUID.getKey(fluid));
            return new MaskedFluidItemModel(fluid, baked, baker, baker.getModel(GENERATED).getTopTransforms(), transformation);
        }

        @Override
        public MapCodec<Unbaked> type() {
            return MAP_CODEC;
        }
    }
}
