package dev.gkissel.forgeweave.client;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Transformation;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.BlockElement;
import net.minecraft.client.renderer.block.model.BlockElementFace;
import net.minecraft.client.renderer.block.model.BlockFaceUV;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.BlockModelRotation;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import net.neoforged.neoforge.client.model.QuadTransformers;
import net.neoforged.neoforge.client.model.geometry.UnbakedGeometryHelper;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

/**
 * The spear in a hand (issue #1261), and the trident (issue #1326): the icon, with {@link #EXTRA_PIXELS} more pixels of shaft. Vanilla
 * draws its spear twice, a 16x16 icon and a 32x32 picture for the hand. Our textures stay at 16x16, and a
 * diagonal shaft repeats itself, so the hand gets the same length from geometry instead: the butt end moves
 * out along the diagonal and the shaft's own pixels fill the gap.
 *
 * <p>Everything else on the icon stays where it is on the spear. That is what makes the material finishes,
 * the Broken head and the modifier overlays right in the hand with no art of their own.
 *
 * <p>A shaft made from a texture that is not a diagonal would come out broken, but every art set's is: the
 * tool diagonal is the rule the whole set is drawn on.
 */
final class SpearHeldModel {

    /**
     * Pixels of shaft added, a multiple of the shaft's 2-pixel pattern. 30 pixels in all, against the 32
     * of vanilla's, at the same pixel size.
     */
    static final int EXTRA_PIXELS = 14;
    /** Diagonal pixels, counted from the butt corner: the end cap, then one repeat of the pattern. */
    private static final int CAP = 4;
    private static final int PATTERN = 4;
    private static final int SPRITE = 16;

    /**
     * What {@code ItemOverrides} hands the renderer: the icon everywhere but in a hand and in flight. Made anew each
     * frame, because it carries whose hand. {@code held} is the cached part.
     */
    static BakedModel inHand(BakedModel icon, BakedModel held, @Nullable LivingEntity holder) {
        return new BakedModelWrapper<>(icon) {
            @Override
            public BakedModel applyTransform(ItemDisplayContext context, PoseStack poseStack, boolean leftHand) {
                if (context == ItemDisplayContext.NONE) { // A thrown one, which its renderer has placed.
                    return held;
                }
                boolean thirdPerson = context == ItemDisplayContext.THIRD_PERSON_LEFT_HAND
                        || context == ItemDisplayContext.THIRD_PERSON_RIGHT_HAND;
                if (!thirdPerson && !context.firstPerson()) {
                    return icon.applyTransform(context, poseStack, leftHand);
                }
                if (thirdPerson && holder instanceof Player) { // A mob's arm has no spear pose, so its spear keeps still.
                    SpearPose.of(holder, context == ItemDisplayContext.THIRD_PERSON_LEFT_HAND
                            ? HumanoidArm.LEFT : HumanoidArm.RIGHT).moveInHand(poseStack);
                }
                return held.applyTransform(context, poseStack, leftHand);
            }

            @Override
            public ItemOverrides getOverrides() {
                return ItemOverrides.EMPTY;
            }
        };
    }

    /** {@code icon}'s quads with the shaft drawn out, centered on the item like any other model. */
    static BakedModel lengthen(BakedModel icon) {
        List<BakedQuad> quads = new ArrayList<>();
        BakedQuad shaft = null;
        for (BakedQuad quad : icon.getQuads(null, null, RandomSource.create(0L))) {
            if (quad.getSprite().contents().name().getPath().endsWith("handle")) {
                shaft = quad;
            } else {
                quads.add(quad);
            }
        }
        if (shaft != null) {
            TextureAtlasSprite sprite = shaft.getSprite();
            quads.addAll(UnbakedGeometryHelper.bakeElements(shaftElements(sprite.contents(), shaft.getTintIndex()),
                    material -> sprite, BlockModelRotation.X0_Y0));
        }
        float centered = EXTRA_PIXELS / 2.0F / SPRITE;
        List<BakedQuad> moved = List.copyOf(QuadTransformers.applying(new Transformation(
                new Vector3f(centered, centered, 0.0F), null, null, null)).process(quads));
        return new BakedModelWrapper<>(icon) {
            @Override
            public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource rand) {
                return side == null ? moved : List.of();
            }

            @Override
            public BakedModel applyTransform(ItemDisplayContext context, PoseStack poseStack, boolean leftHand) {
                super.applyTransform(context, poseStack, leftHand);
                return this;
            }

            @Override
            public List<BakedModel> getRenderPasses(ItemStack stack, boolean fabulous) {
                return List.of(this);
            }
        };
    }

    /** Where a pixel of the lengthened shaft is, counted from the icon's top left, and what it looks like. */
    private record Pixel(int x, int y) {}

    private static List<BlockElement> shaftElements(SpriteContents sprite, int tint) {
        int scale = Math.max(1, sprite.width() / SPRITE); // A resource pack may draw the shaft finer.
        int size = SPRITE * scale;
        Map<Pixel, Pixel> shaft = new HashMap<>();
        for (int x = 0; x < size; x++) {
            for (int y = 0; y < size; y++) {
                if (sprite.isTransparent(0, x, y)) {
                    continue;
                }
                Pixel source = new Pixel(x, y);
                int along = (x + size - 1 - y) / scale;
                int out = along < CAP ? EXTRA_PIXELS * scale : 0;
                shaft.put(new Pixel(x - out, y + out), source);
                if (along >= CAP && along < CAP + PATTERN) {
                    for (int step = PATTERN / 2; step <= EXTRA_PIXELS; step += PATTERN / 2) {
                        shaft.put(new Pixel(x - step * scale, y + step * scale), source);
                    }
                }
            }
        }
        float unit = (float) SPRITE / size;
        List<BlockElement> elements = new ArrayList<>();
        shaft.forEach((at, source) -> elements.add(element(shaft, at, source, unit, tint)));
        return elements;
    }

    /** One pixel, as deep as vanilla makes a flat item, without the faces its neighbors cover. */
    private static BlockElement element(Map<Pixel, Pixel> shaft, Pixel at, Pixel source, float unit, int tint) {
        BlockElementFace face = new BlockElementFace(null, tint, "layer0", new BlockFaceUV(new float[] {
                source.x() * unit, source.y() * unit, (source.x() + 1) * unit, (source.y() + 1) * unit}, 0));
        Map<Direction, BlockElementFace> faces = new EnumMap<>(Direction.class);
        faces.put(Direction.NORTH, face);
        faces.put(Direction.SOUTH, face);
        if (!shaft.containsKey(new Pixel(at.x(), at.y() - 1))) {
            faces.put(Direction.UP, face);
        }
        if (!shaft.containsKey(new Pixel(at.x(), at.y() + 1))) {
            faces.put(Direction.DOWN, face);
        }
        if (!shaft.containsKey(new Pixel(at.x() - 1, at.y()))) {
            faces.put(Direction.WEST, face);
        }
        if (!shaft.containsKey(new Pixel(at.x() + 1, at.y()))) {
            faces.put(Direction.EAST, face);
        }
        return new BlockElement(new Vector3f(at.x() * unit, SPRITE - (at.y() + 1) * unit, 7.5F),
                new Vector3f((at.x() + 1) * unit, SPRITE - at.y() * unit, 8.5F), faces, null, true);
    }

    private SpearHeldModel() {}
}
