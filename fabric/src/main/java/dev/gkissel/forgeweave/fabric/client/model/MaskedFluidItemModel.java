package dev.gkissel.forgeweave.fabric.client.model;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Function;
import java.util.function.Supplier;

import com.google.gson.JsonDeserializationContext;
import com.google.gson.JsonObject;

import net.fabricmc.fabric.api.renderer.v1.RendererAccess;
import net.fabricmc.fabric.api.renderer.v1.material.RenderMaterial;
import net.fabricmc.fabric.api.renderer.v1.mesh.QuadEmitter;
import net.fabricmc.fabric.api.renderer.v1.render.RenderContext;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.BlockElementFace;
import net.minecraft.client.renderer.block.model.BlockFaceUV;
import net.minecraft.client.renderer.block.model.FaceBakery;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.BlockModelRotation;
import net.minecraft.client.resources.model.Material;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.ModelState;
import net.minecraft.client.resources.model.SimpleBakedModel;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.GsonHelper;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;

import org.joml.Vector3f;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.fluid.ForgeweaveFluids;

import javax.annotation.Nullable;

/**
 * Draws a fluid's still texture in the shape of a mask, as one flat layer over a flat item. Our buckets put it
 * on top of vanilla's empty one.
 */
public final class MaskedFluidItemModel extends BakedModelWrapper<BakedModel> {
    public static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath(Forgeweave.MODID, "masked_fluid");
    /** The tint index of the fluid. The flat item has 0. */
    private static final int FLUID_LAYER = 1;
    /** The game's flat items end at 8.5 on the front and 7.5 on the back. This is just past both. */
    private static final float FRONT = 8.52F;
    private static final float BACK = 7.48F;

    private final List<BakedQuad> item;
    private final List<BakedQuad> fluid;
    private final List<BakedQuad> all;
    private final boolean glows;

    private MaskedFluidItemModel(BakedModel base, List<BakedQuad> item, List<BakedQuad> fluid, boolean glows) {
        super(base);
        this.item = List.copyOf(item);
        this.fluid = List.copyOf(fluid);
        this.glows = glows;
        List<BakedQuad> all = new ArrayList<>(item);
        all.addAll(fluid);
        this.all = List.copyOf(all);
    }

    @Override
    public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource random) {
        return side == null ? all : List.of();
    }

    /** A fluid that gives light ignores the dark, which the game's own way of drawing items has no word for. */
    @Override
    public boolean isVanillaAdapter() {
        return !glows;
    }

    @Override
    public void emitItemQuads(ItemStack stack, Supplier<RandomSource> random, RenderContext context) {
        QuadEmitter emitter = context.getEmitter();
        RenderMaterial plain = RendererAccess.INSTANCE.getRenderer().materialFinder().find();
        RenderMaterial glowing = RendererAccess.INSTANCE.getRenderer().materialFinder().emissive(true).find();
        item.forEach(quad -> emitter.fromVanilla(quad, plain, null).emit());
        for (BakedQuad quad : fluid) {
            emitter.fromVanilla(quad, glowing, null);
            // Lit from above, however the hand holds it, as on NeoForge.
            for (int corner = 0; corner < 4; corner++) {
                emitter.normal(corner, 0.0F, 1.0F, 0.0F);
            }
            emitter.emit();
        }
    }

    /** A rectangle of the mask, in sixteenths of the item and from its top left corner. */
    private record Area(float left, float top, float right, float bottom) {
        private static final FaceBakery BAKERY = new FaceBakery();

        private BakedQuad face(Direction side, TextureAtlasSprite sprite) {
            boolean front = side == Direction.SOUTH;
            float z = front ? FRONT : BACK;
            // The texture's pixels stay where they are on the item, so the back shows them mirrored.
            float[] uvs = front ? new float[] {left, top, right, bottom} : new float[] {right, top, left, bottom};
            return BAKERY.bakeQuad(new Vector3f(left, 16 - bottom, z), new Vector3f(right, 16 - top, z),
                    new BlockElementFace(null, FLUID_LAYER, "", new BlockFaceUV(uvs, 0)), sprite, side, BlockModelRotation.X0_Y0, null, true);
        }
    }

    /** The areas of a mask. One that is animated keeps the shape of its first frame. */
    private static List<Area> shape(SpriteContents pixels) {
        int width = pixels.width();
        int height = pixels.height();
        boolean[][] open = new boolean[height][width];
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                open[y][x] = !pixels.isTransparent(0, x, y);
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
        return areas;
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

    /** The model as its file has it: a {@code fluid}, and the textures {@code base} and {@code mask}. */
    public record Unbaked(Fluid fluid) implements IUnbakedGeometry<Unbaked> {
        public static Unbaked read(JsonObject json, JsonDeserializationContext context) {
            return new Unbaked(BuiltInRegistries.FLUID.get(ResourceLocation.parse(GsonHelper.getAsString(json, "fluid"))));
        }

        private ResourceLocation stillTexture() {
            for (ForgeweaveFluids.MoltenMetal ours : ForgeweaveFluids.all()) {
                if (ours.still().get() == fluid) {
                    return ours.stillTexture();
                }
            }
            throw new IllegalStateException("Not a fluid of ours: " + BuiltInRegistries.FLUID.getKey(fluid));
        }

        @Override
        public BakedModel bake(IGeometryBakingContext context, ModelBaker baker, Function<Material, TextureAtlasSprite> spriteGetter,
                ModelState modelState, ItemOverrides overrides) {
            TextureAtlasSprite base = spriteGetter.apply(context.getMaterial("base"));
            TextureAtlasSprite still = spriteGetter.apply(new Material(TextureAtlas.LOCATION_BLOCKS, stillTexture()));
            List<BakedQuad> item = UnbakedGeometryHelper.bakeElements(
                    UnbakedGeometryHelper.createUnbakedItemElements(0, base), any -> base, modelState);
            List<BakedQuad> faces = new ArrayList<>();
            for (Area area : shape(spriteGetter.apply(context.getMaterial("mask")).contents())) {
                faces.add(area.face(Direction.SOUTH, still));
                faces.add(area.face(Direction.NORTH, still));
            }
            BakedModel flat = ((FileContext) context).builder(overrides).particle(still).build();
            return new MaskedFluidItemModel(flat, item, faces, fluid.getFluidType().getLightLevel() > 0);
        }
    }
}
