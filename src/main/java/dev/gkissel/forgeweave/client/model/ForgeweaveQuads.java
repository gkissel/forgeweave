package dev.gkissel.forgeweave.client.model;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntUnaryOperator;
import java.util.function.Supplier;

import javax.annotation.Nullable;

import com.mojang.blaze3d.platform.Transparency;
import com.mojang.math.Quadrant;
import com.mojang.math.Transformation;

import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector3f;
import org.joml.Vector3fc;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.dispatch.BlockModelRotation;
import net.minecraft.client.renderer.block.dispatch.ModelState;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.item.ModelRenderProperties;
import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.cuboid.CuboidFace;
import net.minecraft.client.resources.model.cuboid.FaceBakery;
import net.minecraft.client.resources.model.cuboid.ItemModelGenerator;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.geometry.ItemQuads;
import net.minecraft.client.resources.model.geometry.QuadCollection;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.client.resources.model.sprite.SpriteId;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

import net.neoforged.neoforge.client.model.ExtraFaceData;
import net.neoforged.neoforge.client.model.quad.BakedColors;
import net.neoforged.neoforge.client.model.quad.MutableQuad;
import net.neoforged.neoforge.client.model.quad.QuadTransforms;

/**
 * The quad-level helpers Forgeweave's per-stack item and block models share on 26.1: re-pointing a
 * baked quad at another sprite (the table's crafting wood, a tool's material finish), extruding one
 * sprite into item-layer geometry at render time (a modifier overlay), and filling the single
 * {@link ItemStackRenderState} layer a model resolves to -- {@code CuboidItemModelWrapper#update}
 * with the quads and tints chosen per stack.
 */
public final class ForgeweaveQuads {
    /** Runtime baking has no model baker to intern through; nothing here is shared widely enough to need it. */
    static final ModelBaker.Interner NO_INTERNING = new ModelBaker.Interner() {
        @Override
        public Vector3fc vector(Vector3fc vector) {
            return vector;
        }

        @Override
        public BakedQuad.MaterialInfo materialInfo(BakedQuad.MaterialInfo material) {
            return material;
        }
    };

    /** {@code ItemModelGenerator}'s own front and back face UVs. */
    private static final CuboidFace.UVs SOUTH_FACE_UVS = new CuboidFace.UVs(0.0F, 0.0F, 16.0F, 16.0F);
    private static final CuboidFace.UVs NORTH_FACE_UVS = new CuboidFace.UVs(16.0F, 0.0F, 0.0F, 16.0F);

    /** How much thicker than the sprite the repeated shaft is, so it wins where the two overlap. */
    private static final float LONG_SHAFT_DEPTH_GROWTH = 0.0125F;

    private ForgeweaveQuads() {}

    /**
     * {@code quads} plus a copy of the handle layer, the model's layer 0, moved {@code pixels} down the
     * sprite's diagonal. The copy keeps its tint index, so it takes the handle's finish like the
     * original. It is a hair thicker so that it wins over the icon's butt cap where the two overlap.
     */
    public static List<BakedQuad> withLongShaft(List<BakedQuad> quads, int pixels) {
        float step = -pixels / 16.0F;
        Transformation down = new Transformation(new Matrix4f()
                .translation(step, step, 0.5F)
                .scale(1.0F, 1.0F, 1.0F + LONG_SHAFT_DEPTH_GROWTH)
                .translate(0.0F, 0.0F, -0.5F));
        List<BakedQuad> all = new ArrayList<>(quads);
        for (BakedQuad quad : quads) {
            if (quad.materialInfo().tintIndex() == 0) {
                all.add(QuadTransforms.applyTransformation(quad, down));
            }
        }
        return List.copyOf(all);
    }

    /**
     * {@code quad} drawing the same region of {@code target} it drew of its own sprite -- a straight
     * normalise/denormalise of the baked UVs, so both sprites must share a layout (the 16x16 block and
     * item sprites every caller swaps between do). The chunk layer and item render type come from
     * {@code target} too: the render type names the atlas that gets drawn, and a source quad under
     * {@code textures/item/} is on the item atlas while every finish is on the block atlas.
     */
    public static BakedQuad retexture(BakedQuad quad, TextureAtlasSprite target, int tintIndex) {
        return new MutableQuad().setFrom(quad)
                .setSpriteAndMoveUv(new Material.Baked(target, false))
                .setTintIndex(tintIndex)
                .toBakedQuad();
    }

    /**
     * One {@code item/generated} layer of {@code sprite} -- the front and back faces plus the pixel
     * edges vanilla's {@code ItemModelGenerator} extrudes -- baked at {@code tintIndex} under {@code
     * state}. The runtime twin of what a model JSON's {@code layerN} bakes to.
     */
    public static List<BakedQuad> extrude(TextureAtlasSprite sprite, int tintIndex, ModelState state) {
        BakedQuad.MaterialInfo info = BakedQuad.MaterialInfo.of(new Material.Baked(sprite, false), sprite.transparency(),
                tintIndex, null, 0, true);
        Vector3f from = new Vector3f(0.0F, 0.0F, 7.5F);
        Vector3f to = new Vector3f(16.0F, 16.0F, 8.5F);
        QuadCollection.Builder builder = new QuadCollection.Builder();
        builder.addUnculledFace(FaceBakery.bakeQuad(NO_INTERNING, from, to, SOUTH_FACE_UVS, Quadrant.R0, info,
                Direction.SOUTH, state, null, ExtraFaceData.DEFAULT));
        builder.addUnculledFace(FaceBakery.bakeQuad(NO_INTERNING, from, to, NORTH_FACE_UVS, Quadrant.R0, info,
                Direction.NORTH, state, null, ExtraFaceData.DEFAULT));
        ItemModelGenerator.bakeSideFaces(builder, NO_INTERNING, state, info, 0, ExtraFaceData.DEFAULT);
        return builder.build().getAll();
    }

    /** One face of a block, from {@code from} to {@code to} in sixteenths, showing {@code uvs} of {@code frame}. */
    static BakedQuad blockFace(Direction facing, Vector3fc from, Vector3fc to, Material.Baked frame, CuboidFace.UVs uvs,
            int tintIndex) {
        Transparency transparency = frame.forceTranslucent() ? Transparency.TRANSLUCENT : frame.sprite().transparency();
        return FaceBakery.bakeQuad(NO_INTERNING, from, to, uvs, Quadrant.R0,
                BakedQuad.MaterialInfo.of(frame, transparency, tintIndex, null, 0, true), facing, BlockModelRotation.IDENTITY,
                null, ExtraFaceData.DEFAULT);
    }

    /** {@code quad} moved by {@code transformation}, with what {@code colors} says of its tint baked in and the tint gone. */
    public static BakedQuad placed(BakedQuad quad, Transformation transformation, IntUnaryOperator colors) {
        BakedQuad placed = QuadTransforms.applyTransformation(quad, transformation);
        BakedQuad.MaterialInfo info = placed.materialInfo();
        BakedColors baked = info.isTinted() ? BakedColors.of(colors.applyAsInt(info.tintIndex())) : placed.bakedColors();
        return new BakedQuad(placed.position0(), placed.position1(), placed.position2(), placed.position3(),
                placed.packedUV0(), placed.packedUV1(), placed.packedUV2(), placed.packedUV3(), placed.direction(),
                new BakedQuad.MaterialInfo(info.sprite(), info.layer(), info.itemRenderType(), info.itemGlintRenderType(),
                        info.itemGlintSpecialRenderType(), -1, info.shadeDirectionOverride(),
                        info.lightEmission(), info.ambientOcclusion()),
                placed.bakedNormals(), baked);
    }

    /** {@code id} on the block atlas, or {@code null} when no such sprite was stitched. */
    @Nullable
    public static TextureAtlasSprite blockSprite(Identifier id) {
        TextureAtlasSprite sprite = Minecraft.getInstance().getAtlasManager()
                .get(new SpriteId(TextureAtlas.LOCATION_BLOCKS, id));
        return sprite.contents().name().equals(MissingTextureAtlasSprite.getLocation()) ? null : sprite;
    }

    /**
     * Appends the one layer a Forgeweave item model draws: {@code CuboidItemModelWrapper#update}
     * verbatim, with {@code quads} and {@code tints} picked per stack by the caller and {@code
     * identity} standing in for them in the GUI render cache's key.
     */
    public static void fillLayer(ItemStackRenderState output, ItemStack stack, ItemDisplayContext displayContext,
            Object identity, List<BakedQuad> quads, int[] tints, ModelRenderProperties properties,
            Matrix4fc transformation, Supplier<Vector3fc[]> extents) {
        output.appendModelIdentityElement(identity);
        ItemStackRenderState.LayerRenderState layer = output.newLayer();
        if (stack.hasFoil()) {
            layer.setFoilType(ItemStackRenderState.FoilType.STANDARD);
            output.setAnimated();
            output.appendModelIdentityElement(ItemStackRenderState.FoilType.STANDARD);
        }
        for (int tint : tints) {
            layer.tintLayers().add(tint);
            output.appendModelIdentityElement(tint);
        }
        layer.setExtents(extents);
        layer.setLocalTransform(transformation);
        properties.applyToLayer(layer, displayContext);
        layer.setQuads(ItemQuads.split(quads));
        for (BakedQuad quad : quads) {
            if ((quad.materialInfo().flags() & BakedQuad.FLAG_ANIMATED) != 0) {
                output.setAnimated();
                break;
            }
        }
    }
}
