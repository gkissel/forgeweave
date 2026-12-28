package dev.gkissel.forgeweave.fabric.client.model;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Supplier;

import com.google.common.base.Suppliers;
import com.mojang.blaze3d.platform.Transparency;
import com.mojang.math.Quadrant;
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
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.ResolvedModel;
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

import dev.gkissel.forgeweave.Forgeweave;

/**
 * Draws a fluid's still texture in the shape of a mask, as one flat layer over a flat item. Our buckets put it
 * on top of vanilla's empty one.
 */
public final class MaskedFluidItemModel implements ItemModel {
    public static final Identifier ID = Identifier.fromNamespaceAndPath(Forgeweave.MODID, "masked_fluid");

    /** Vanilla's flat items end at 8.5 on the front and 7.5 on the back. This is just past both. */
    private static final float FRONT = 8.52F;
    private static final float BACK = 7.48F;
    private static final int FULL_LIGHT = 15;

    private final Fluid fluid;
    private final List<Area> shape;
    private final ItemTransforms transforms;
    private final boolean usesBlockLight;
    private final Matrix4fc transformation;
    @Nullable
    private Layer layer;

    private MaskedFluidItemModel(Fluid fluid, List<Area> shape, ResolvedModel flatItem, Matrix4fc transformation) {
        this.fluid = fluid;
        this.shape = shape;
        this.transforms = flatItem.getTopTransforms();
        this.usesBlockLight = flatItem.getTopGuiLight().lightLikeBlock();
        this.transformation = transformation;
    }

    @Override
    public void update(ItemStackRenderState output, ItemStack stack, ItemModelResolver resolver, ItemDisplayContext context,
            @Nullable ClientLevel level, @Nullable ItemOwner owner, int seed) {
        Layer drawn = layer();
        ItemStackRenderState.LayerRenderState state = output.newLayer();
        output.appendModelIdentityElement(drawn);
        drawn.properties.applyToLayer(state, context);
        state.setLocalTransform(transformation);
        state.setExtents(drawn.extents);
        state.setQuads(drawn.quads);
        state.tintLayers().add(drawn.tint);
        if (drawn.animated) {
            output.setAnimated();
        }
        if (stack.hasFoil()) {
            state.setFoilType(ItemStackRenderState.FoilType.STANDARD);
            output.setAnimated();
            output.appendModelIdentityElement(ItemStackRenderState.FoilType.STANDARD);
        }
    }

    /**
     * The game bakes fluid models after item models, so the fluid is looked up when the item is drawn. The
     * layer is made again when the fluid has another model than last time.
     */
    private Layer layer() {
        FluidModel model = Minecraft.getInstance().getModelManager().getFluidStateModelSet().get(fluid.defaultFluidState());
        if (layer == null || layer.model != model) {
            layer = new Layer(model);
        }
        return layer;
    }

    /** What is drawn for one model of the fluid. */
    private final class Layer {
        private final FluidModel model;
        private final ItemQuads quads;
        private final Supplier<Vector3fc[]> extents;
        private final ModelRenderProperties properties;
        private final int tint;
        private final boolean animated;

        private Layer(FluidModel model) {
            this.model = model;
            Material.Baked still = model.stillMaterial();
            SpriteContents texture = still.sprite().contents();
            Transparency transparency = still.forceTranslucent() ? Transparency.TRANSLUCENT : texture.transparency();
            BakedQuad.MaterialInfo material = fluid.getFluidType().getLightLevel() > 0 ? glowing(still, transparency)
                    : BakedQuad.MaterialInfo.of(still, transparency, 0, null, 0);
            List<BakedQuad> faces = new ArrayList<>();
            for (Area area : shape) {
                faces.add(area.face(Direction.SOUTH, material));
                faces.add(area.face(Direction.NORTH, material));
            }
            quads = ItemQuads.split(faces);
            extents = Suppliers.memoize(() -> CuboidItemModelWrapper.computeExtents(faces));
            properties = new ModelRenderProperties(usesBlockLight, still, transforms);
            tint = model.tintSource() == null ? -1 : model.tintSource().color(fluid.defaultFluidState().createLegacyBlock());
            animated = texture.isAnimated();
        }
    }

    /**
     * A fluid that gives any light shows its texture at full brightness, without the shade a flat item gets when
     * it is turned. That is how NeoForge's buckets look. Spider eyes are drawn the same way. Under an enchantment
     * glint, which that way has no room for, the fluid ignores the dark but still takes the shade.
     */
    private static BakedQuad.MaterialInfo glowing(Material.Baked still, Transparency transparency) {
        BakedQuad.MaterialInfo lit = BakedQuad.MaterialInfo.of(still, transparency, 0, null, FULL_LIGHT);
        return new BakedQuad.MaterialInfo(lit.sprite(), lit.layer(), RenderTypes.eyes(still.sprite().atlasLocation()),
                lit.itemGlintRenderType(), lit.itemGlintSpecialRenderType(), lit.tintIndex(), lit.shadeDirectionOverride(),
                lit.lightEmission());
    }

    /** A rectangle of the mask, in sixteenths of the item and from its top left corner. */
    private record Area(float left, float top, float right, float bottom) {
        private BakedQuad face(Direction side, BakedQuad.MaterialInfo material) {
            boolean front = side == Direction.SOUTH;
            float z = front ? FRONT : BACK;
            // The texture's pixels stay where they are on the item, so the back shows them mirrored.
            CuboidFace.UVs uvs = front ? new CuboidFace.UVs(left, top, right, bottom) : new CuboidFace.UVs(right, top, left, bottom);
            return FaceBakery.bakeQuad(AS_IS, new Vector3f(left, 16 - bottom, z), new Vector3f(right, 16 - top, z), uvs,
                    Quadrant.R0, material, side, BlockModelRotation.IDENTITY, null);
        }
    }

    /** The game shares equal corners between models while it bakes. These quads are made later. */
    private static final ModelBaker.Interner AS_IS = new ModelBaker.Interner() {
        @Override
        public Vector3fc vector(Vector3fc vector) {
            return vector;
        }

        @Override
        public BakedQuad.MaterialInfo materialInfo(BakedQuad.MaterialInfo material) {
            return material;
        }
    };

    /** The areas of a mask, worked out once for all the items that use it. */
    private record Shape(TextureAtlasSprite mask) implements ModelBaker.SharedOperationKey<List<Area>> {
        @Override
        public List<Area> compute(ModelBaker baker) {
            SpriteContents pixels = mask.contents();
            int width = pixels.width();
            int height = pixels.height();
            // A mask that is animated keeps the shape of its first frame.
            int frame = pixels.getUniqueFrames().getInt(0);
            boolean[][] open = new boolean[height][width];
            for (int y = 0; y < height; y++) {
                for (int x = 0; x < width; x++) {
                    open[y][x] = !pixels.isTransparent(frame, x, y);
                }
            }
            List<Area> areas = new ArrayList<>();
            for (int y = 0; y < height; y++) {
                for (int x = 0; x < width; x++) {
                    if (!open[y][x]) {
                        continue;
                    }
                    int right = x;
                    while (right < width && open[y][right]) {
                        right++;
                    }
                    int bottom = y;
                    while (bottom < height && take(open[bottom], x, right)) {
                        bottom++;
                    }
                    areas.add(new Area(x * 16F / width, y * 16F / height, right * 16F / width, bottom * 16F / height));
                }
            }
            return List.copyOf(areas);
        }

        /** Closes the pixels from {@code left} up to {@code right}, if all of them are open. */
        private static boolean take(boolean[] row, int left, int right) {
            for (int x = left; x < right; x++) {
                if (!row[x]) {
                    return false;
                }
            }
            Arrays.fill(row, left, right, false);
            return true;
        }
    }

    /** The model as its file has it. */
    public record Unbaked(Fluid fluid, Identifier mask) implements ItemModel.Unbaked {
        public static final MapCodec<Unbaked> MAP_CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
                BuiltInRegistries.FLUID.byNameCodec().fieldOf("fluid").forGetter(Unbaked::fluid),
                Identifier.CODEC.fieldOf("mask").forGetter(Unbaked::mask)).apply(instance, Unbaked::new));

        private static final Identifier FLAT_ITEM = Identifier.withDefaultNamespace("item/generated");

        @Override
        public MapCodec<Unbaked> type() {
            return MAP_CODEC;
        }

        @Override
        public void resolveDependencies(Resolver resolver) {
            resolver.markDependency(FLAT_ITEM);
        }

        @Override
        public ItemModel bake(ItemModel.BakingContext context, Matrix4fc transformation) {
            ModelBaker baker = context.blockModelBaker();
            TextureAtlasSprite sprite = baker.materials().get(new Material(mask), () -> ID + " of " + fluid).sprite();
            return new MaskedFluidItemModel(fluid, baker.compute(new Shape(sprite)), baker.getModel(FLAT_ITEM), transformation);
        }
    }
}
