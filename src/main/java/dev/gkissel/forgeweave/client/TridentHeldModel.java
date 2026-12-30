package dev.gkissel.forgeweave.client;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.BlockElement;
import net.minecraft.client.renderer.block.model.BlockElementFace;
import net.minecraft.client.renderer.block.model.BlockFaceUV;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.block.model.ItemTransform;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.BlockModelRotation;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import net.neoforged.neoforge.client.model.geometry.UnbakedGeometryHelper;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

import dev.gkissel.forgeweave.tool.ToolArt;

/**
 * The trident in a hand and in flight (issue #1326): a model with volume, as long as vanilla's and held in
 * the same place, where the inventory shows the flat icon.
 *
 * <p>It has no texture of its own. Every block of it takes its colors from a pixel of the icon, so the
 * material finishes, the Broken blade and the modifier overlays are right on it with no art of their own.
 * {@link Layer} finds those pixels in the layers themselves, whatever they look like. All it asks of them is
 * the shaft on the icon's diagonal, butt at the bottom left, and each prong in the layer of its part.
 */
final class TridentHeldModel {

    /** One pixel of the icon. */
    private record Pixel(int x, int y) {
        /** How far up the tool it is, from the butt. */
        int along() {
            return x + SPRITE - 1 - y;
        }

        /** How far off the shaft's line it is, negative above it. */
        int across() {
            return x + y - (SPRITE - 1);
        }
    }

    /**
     * One block of the model, in pixels, y up, with the crossbar's top at 0.
     *
     * @param layer the icon's layer it belongs to
     * @param face the pixel its front, back, top and bottom show
     * @param side the pixel its two sides show
     * @param marked whether modifier overlays on those pixels show here too, false where the shaft repeats
     */
    private record Cell(String layer, float x0, float y0, float z0, float x1, float y1, float z1, Pixel face,
            Pixel side, boolean marked) {}

    /** The painted pixels of one layer of the icon, undamaged and in its own greys. */
    private record Layer(TextureAtlasSprite sprite, List<Pixel> pixels) {

        static Layer of(String name) {
            TextureAtlasSprite sprite = ModifierOverlayModels.blockAtlasSprite(ToolArt.layerTexture("trident", name));
            int scale = scale(sprite.contents());
            List<Pixel> pixels = new ArrayList<>();
            for (int x = 0; x < SPRITE; x++) {
                for (int y = 0; y < SPRITE; y++) {
                    if (!sprite.contents().isTransparent(0, x * scale, y * scale)) {
                        pixels.add(new Pixel(x, y));
                    }
                }
            }
            if (pixels.isEmpty()) {
                pixels.add(new Pixel(0, 0));
            }
            return new Layer(sprite, pixels);
        }

        private int light(Pixel pixel) {
            int scale = scale(sprite.contents());
            return sprite.getPixelRGBA(0, pixel.x() * scale, pixel.y() * scale) & 0xFF;
        }

        private int first() {
            return pixels.stream().mapToInt(Pixel::along).min().orElseThrow();
        }

        private int last() {
            return pixels.stream().mapToInt(Pixel::along).max().orElseThrow();
        }

        /** The pixels {@code part} of the way up this layer, 0 to 1. */
        private List<Pixel> band(float part) {
            float along = Mth.lerp(part, first(), last());
            int distance = pixels.stream().mapToInt(pixel -> Math.round(Math.abs(pixel.along() - along))).min().orElseThrow();
            return pixels.stream().filter(pixel -> Math.abs(pixel.along() - along) <= distance + 1).toList();
        }

        /** The lightest pixel there. */
        Pixel light(float part) {
            return band(part).stream().max(Comparator.comparingInt(this::light)).orElseThrow();
        }

        /** The darkest pixel there, for a side. */
        Pixel dark(float part) {
            return band(part).stream().min(Comparator.comparingInt(this::light)).orElseThrow();
        }

        /** The pixel there closest to halfway between those two. */
        Pixel middle(float part) {
            float half = (light(light(part)) + light(dark(part))) / 2.0F;
            return band(part).stream().min(Comparator.comparingDouble(pixel -> Math.abs(light(pixel) - half))).orElseThrow();
        }

        /** The pixel there that is nearest to {@code across}. */
        Pixel at(float part, int across) {
            return band(part).stream().min(Comparator.comparingInt(pixel -> Math.abs(pixel.across() - across))).orElseThrow();
        }
    }

    private static final int SPRITE = 16;
    private static final int SHAFT = 25;
    /** Blocks at the shaft's top and butt that show the icon's own ends. The ones between repeat its middle. */
    private static final int TOP = 5;
    private static final int BUTT = 2;
    /** How far an overlay stands off the block under it. */
    private static final float OVERLAY = 0.03F;

    private static int scale(SpriteContents sprite) {
        return Math.max(1, sprite.width() / SPRITE); // A resource pack may draw the icon finer.
    }

    private static List<Cell> cells() {
        List<Cell> cells = new ArrayList<>();
        Layer handle = Layer.of("handle");
        for (int i = 0; i < SHAFT; i++) {
            boolean butt = i < BUTT;
            boolean top = i >= SHAFT - TOP;
            float part = butt ? 0.2F + 0.1F * i : top ? 1.0F - 0.13F * (SHAFT - 1 - i) : 0.3F + 0.1F * ((i - BUTT) % 4);
            cells.add(column("handle", 0.0F, i - 27.0F, handle.at(part, 0), handle.at(part, -1), butt || top));
        }
        // A thicker collar where the shaft meets the crossbar, and the crossbar's middle.
        Layer head = Layer.of("head");
        cells.add(new Cell("head", -1.0F, -2.0F, -0.75F, 1.0F, -1.0F, 0.75F, head.dark(0.0F), head.dark(0.0F), true));
        cells.add(column("head", 0.0F, -1.0F, head.middle(0.1F), head.middle(0.1F), true));
        for (int i = 0; i < 4; i++) { // The middle prong is 1 pixel longer than the others.
            float part = 0.4F + 0.2F * i;
            cells.add(column("head", 0.0F, i, head.light(part), head.dark(part), true));
        }
        outerProng(cells, "head2", -1);
        outerProng(cells, "head3", 1);
        return List.copyOf(cells);
    }

    /** One of the outer prongs with its half of the crossbar. {@code side} is -1 for the left one. */
    private static void outerProng(List<Cell> cells, String name, int side) {
        Layer layer = Layer.of(name);
        Pixel bar = layer.middle(0.0F);
        cells.add(column(name, side, -1.0F, bar, bar, true));
        cells.add(column(name, 2.0F * side, -1.0F, bar, bar, true));
        for (int i = 0; i < 3; i++) {
            float part = 0.5F + 0.25F * i;
            cells.add(column(name, 2.0F * side, i, layer.light(part), layer.dark(part), true));
        }
    }

    /** A 1x1x1 block centered on {@code x}. */
    private static Cell column(String layer, float x, float y, Pixel face, Pixel side, boolean marked) {
        return new Cell(layer, x - 0.5F, y, -0.5F, x + 0.5F, y + 1.0F, 0.5F, face, side, marked);
    }

    /** What {@code ItemOverrides} hands the renderer: the icon everywhere but in a hand and in flight. */
    static BakedModel inHand(BakedModel icon, BakedModel held, @Nullable LivingEntity holder, ItemStack stack) {
        boolean throwing = holder != null && holder.isUsingItem() && holder.getUseItem() == stack;
        return new BakedModelWrapper<>(icon) {
            @Override
            public BakedModel applyTransform(ItemDisplayContext context, PoseStack poseStack, boolean leftHand) {
                ItemTransform place = placing(context, throwing);
                if (place == null) {
                    return icon.applyTransform(context, poseStack, leftHand);
                }
                place.apply(leftHand, poseStack);
                return held;
            }

            @Override
            public ItemOverrides getOverrides() {
                return ItemOverrides.EMPTY;
            }
        };
    }

    /** How the model is held, in a hand and in flight. {@code null} anywhere else, where the icon is drawn. */
    @Nullable
    static ItemTransform placing(ItemDisplayContext context, boolean throwing) {
        return switch (context) {
            case NONE -> ItemTransform.NO_TRANSFORM; // In flight: ThrownToolRenderer has placed it.
            case FIRST_PERSON_RIGHT_HAND -> place(-3, 17, 1, 0, -90, 25);
            case FIRST_PERSON_LEFT_HAND -> place(13, 17, 1, 0, 90, -25);
            case THIRD_PERSON_RIGHT_HAND -> throwing ? place(8, -17, 9, 0, 90, 180) : place(11, 17, -2, 0, 60, 0);
            case THIRD_PERSON_LEFT_HAND -> throwing ? place(8, -17, -7, 0, 90, 180) : place(3, 17, 12, 0, 60, 0);
            default -> null;
        };
    }

    /**
     * Vanilla's own places for its trident, in the pixels and degrees an item model's {@code display} uses. As
     * with those, the game mirrors them for the left hand.
     */
    private static ItemTransform place(float x, float y, float z, float pitch, float yaw, float roll) {
        return new ItemTransform(new Vector3f(pitch, yaw, roll), new Vector3f(x, y, z).div(SPRITE),
                new Vector3f(1.0F, 1.0F, 1.0F));
    }

    /** The model in the colors of {@code icon}, with whatever layers that has. */
    static BakedModel of(BakedModel icon) {
        Map<TextureAtlasSprite, Integer> layers = new LinkedHashMap<>();
        for (BakedQuad quad : icon.getQuads(null, null, RandomSource.create(0L))) {
            layers.putIfAbsent(quad.getSprite(), quad.getTintIndex());
        }
        List<Cell> cells = cells();
        List<BakedQuad> quads = new ArrayList<>();
        float standOff = 0.0F;
        for (Map.Entry<TextureAtlasSprite, Integer> layer : layers.entrySet()) {
            TextureAtlasSprite sprite = layer.getKey();
            String path = sprite.contents().name().getPath();
            boolean overlay = path.contains("/mods/");
            standOff += overlay ? OVERLAY : 0.0F;
            List<BlockElement> elements = new ArrayList<>();
            for (Cell cell : cells) {
                if (overlay ? cell.marked() : isOf(path, cell.layer())) {
                    element(cell, sprite.contents(), layer.getValue(), overlay ? standOff : 0.0F, elements);
                }
            }
            quads.addAll(UnbakedGeometryHelper.bakeElements(elements, material -> sprite, BlockModelRotation.X0_Y0));
        }
        List<BakedQuad> baked = List.copyOf(quads);
        return new BakedModelWrapper<>(icon) {
            @Override
            public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource rand) {
                return side == null ? baked : List.of();
            }

            @Override
            public List<BakedModel> getRenderPasses(ItemStack stack, boolean fabulous) {
                return List.of(this);
            }
        };
    }

    /** Whether {@code path} is {@code layer}: the plain one, the Broken one or one in a material's finish. */
    private static boolean isOf(String path, String layer) {
        return path.endsWith("/" + layer) || path.endsWith("_" + layer) || path.endsWith("_" + layer + "_broken");
    }

    private static void element(Cell cell, SpriteContents sprite, int tint, float out, List<BlockElement> elements) {
        boolean hasFace = isPainted(sprite, cell.face());
        boolean hasSide = isPainted(sprite, cell.side());
        if (!hasFace && !hasSide) {
            return;
        }
        Pixel face = hasFace ? cell.face() : cell.side();
        Pixel side = hasSide ? cell.side() : cell.face();
        Map<Direction, BlockElementFace> faces = new EnumMap<>(Direction.class);
        for (Direction direction : Direction.values()) {
            Pixel pixel = direction.getAxis() == Direction.Axis.X ? side : face;
            faces.put(direction, new BlockElementFace(null, tint, "layer0", new BlockFaceUV(new float[] {
                    pixel.x(), pixel.y(), pixel.x() + 1, pixel.y() + 1}, 0)));
        }
        elements.add(new BlockElement(new Vector3f(cell.x0() - out, cell.y0() - out, cell.z0() - out),
                new Vector3f(cell.x1() + out, cell.y1() + out, cell.z1() + out), faces, null, true));
    }

    private static boolean isPainted(SpriteContents sprite, Pixel pixel) {
        int scale = scale(sprite);
        return !sprite.isTransparent(0, pixel.x() * scale, pixel.y() * scale);
    }

    private TridentHeldModel() {}
}
