package dev.gkissel.forgeweave.client.model;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import com.mojang.blaze3d.platform.Transparency;
import com.mojang.math.Quadrant;

import org.joml.Vector3f;

import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.dispatch.BlockModelRotation;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.resources.model.SimpleModelWrapper;
import net.minecraft.client.resources.model.cuboid.CuboidFace;
import net.minecraft.client.resources.model.cuboid.FaceBakery;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.geometry.QuadCollection;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;

import net.neoforged.neoforge.client.model.DynamicBlockStateModel;
import net.neoforged.neoforge.client.model.ExtraFaceData;

import dev.gkissel.forgeweave.block.ClearGlassPaneBlock;
import dev.gkissel.forgeweave.block.ClearGlassPaneBlock.Shape;

/**
 * Draws a {@link ClearGlassPaneBlock} with the full block's connected frames (issue #1494): a run of
 * panes shows one outline, not a border around each block.
 *
 * <p>A pane is a post from 7 to 9 with up to four arms. Its large faces are cut into upright strips,
 * each as tall as the block, so two strips always share a whole edge and no gap shows between them. A
 * face that ends in mid-block, at a free end or an outer corner, gets its frame line there from the
 * edge of the sprite. The two-pixel-thick sides are one flat piece of frame.
 */
final class ConnectedPaneBakedModel implements DynamicBlockStateModel {
    /** A pane alone, which also stands in where the game asks for the model without a pane to look at. */
    private static final Shape POST_ONLY = new Shape(0, 0, 0, 0, 0);
    /** The pane's near and far side, in pixels. */
    private static final float NEAR = 7;
    private static final float FAR = 9;

    private final Map<String, Material.Baked> frames;
    private final Map<Shape, BlockStateModelPart> parts = new ConcurrentHashMap<>();

    ConnectedPaneBakedModel(Map<String, Material.Baked> frames) {
        this.frames = Map.copyOf(frames);
    }

    private record GeometryKey(ConnectedPaneBakedModel model, Shape shape) {}

    private static Shape shape(BlockAndTintGetter level, BlockPos pos, BlockState state) {
        return state.getBlock() instanceof ClearGlassPaneBlock ? ClearGlassPaneBlock.shape(level, pos, state) : POST_ONLY;
    }

    @Override
    public void collectParts(BlockAndTintGetter level, BlockPos pos, BlockState state, RandomSource random,
            List<BlockStateModelPart> output) {
        output.add(part(shape(level, pos, state)));
    }

    @Override
    public Object createGeometryKey(BlockAndTintGetter level, BlockPos pos, BlockState state, RandomSource random) {
        return new GeometryKey(this, shape(level, pos, state));
    }

    @Override
    public Material.Baked particleMaterial() {
        return frames.get("normal");
    }

    @Override
    public int materialFlags() {
        return part(POST_ONLY).materialFlags();
    }

    private BlockStateModelPart part(Shape shape) {
        return parts.computeIfAbsent(shape, key -> {
            QuadCollection.Builder quads = new QuadCollection.Builder();
            edges(key, quads);
            largeFaces(key).forEach(quads::addUnculledFace);
            return new SimpleModelWrapper(quads.build(), false, particleMaterial()); // no AO, as vanilla's own pane models
        });
    }

    /** The faces on the block's own boundary: the top and bottom strips and the ends of the arms. */
    private void edges(Shape shape, QuadCollection.Builder quads) {
        strip(shape, ClearGlassPaneBlock.POST, NEAR, NEAR, FAR, FAR, quads);
        for (Direction side : Direction.Plane.HORIZONTAL) {
            if (!shape.arm(side)) {
                continue;
            }
            int bit = ClearGlassPaneBlock.bit(side);
            boolean alongX = side.getAxis() == Direction.Axis.X;
            boolean low = side.getAxisDirection() == Direction.AxisDirection.NEGATIVE;
            float from = low ? 0 : FAR;
            float to = low ? NEAR : 16;
            strip(shape, bit, alongX ? from : NEAR, alongX ? NEAR : from, alongX ? to : FAR, alongX ? FAR : to, quads);
            if ((shape.covered() & bit) == 0) {
                float plane = low ? 0 : 16;
                quads.addCulledFace(side, solid(side, new Vector3f(alongX ? plane : NEAR, 0, alongX ? NEAR : plane),
                        new Vector3f(alongX ? plane : FAR, 16, alongX ? FAR : plane)));
            }
        }
    }

    private void strip(Shape shape, int part, float x0, float z0, float x1, float z1, QuadCollection.Builder quads) {
        if ((shape.above() & part) == 0) {
            quads.addCulledFace(Direction.UP, solid(Direction.UP, new Vector3f(x0, 16, z0), new Vector3f(x1, 16, z1)));
        }
        if ((shape.below() & part) == 0) {
            quads.addCulledFace(Direction.DOWN, solid(Direction.DOWN, new Vector3f(x0, 0, z0), new Vector3f(x1, 0, z1)));
        }
    }

    /** One flat piece of the frame: a single pixel of the isolated frame's left line, stretched. */
    private BakedQuad solid(Direction facing, Vector3f from, Vector3f to) {
        return quad(facing, from, to, frames.get("normal"), 0, 2, 1, 3);
    }

    private List<BakedQuad> largeFaces(Shape shape) {
        List<BakedQuad> quads = new ArrayList<>();
        for (Direction facing : Direction.Plane.HORIZONTAL) {
            boolean alongX = facing.getAxis() == Direction.Axis.Z;
            Direction low = alongX ? Direction.WEST : Direction.NORTH;
            Direction high = low.getOpposite();
            boolean lowEnd = !shape.arm(low) || !joined(shape, low);
            boolean highEnd = !shape.arm(high) || !joined(shape, high);
            List<Part> lowArm = shape.arm(low) ? List.of(part(shape, low)) : List.of();
            List<Part> highArm = shape.arm(high) ? List.of(part(shape, high)) : List.of();
            if (shape.arm(facing)) {
                // The arm toward the viewer splits this side in two; the inner corners get no line.
                run(quads, facing, lowArm, lowEnd, false);
                run(quads, facing, highArm, false, highEnd);
            } else {
                List<Part> parts = new ArrayList<>(lowArm);
                parts.add(new Part(NEAR, FAR, (shape.above() & ClearGlassPaneBlock.POST) != 0,
                        (shape.below() & ClearGlassPaneBlock.POST) != 0));
                parts.addAll(highArm);
                run(quads, facing, parts, lowEnd, highEnd);
            }
        }
        return List.copyOf(quads);
    }

    private static boolean joined(Shape shape, Direction side) {
        return (shape.joined() & ClearGlassPaneBlock.bit(side)) != 0;
    }

    /** A stretch of one large face, and whether the same pane goes on above and below it. */
    private record Part(float from, float to, boolean above, boolean below) {}

    private static Part part(Shape shape, Direction arm) {
        int bit = ClearGlassPaneBlock.bit(arm);
        boolean low = arm.getAxisDirection() == Direction.AxisDirection.NEGATIVE;
        return new Part(low ? 0 : FAR, low ? NEAR : 16, (shape.above() & bit) != 0, (shape.below() & bit) != 0);
    }

    /** Neighbouring parts of one face, with a frame line at its low and high end where asked for. */
    private void run(List<BakedQuad> quads, Direction facing, List<Part> parts, boolean lowLine, boolean highLine) {
        for (int i = 0; i < parts.size(); i++) {
            Part part = parts.get(i);
            while (i + 1 < parts.size() && parts.get(i + 1).above() == part.above() && parts.get(i + 1).below() == part.below()) {
                i++;
                part = new Part(part.from(), parts.get(i).to(), part.above(), part.below());
            }
            boolean first = part.from() == parts.getFirst().from();
            boolean last = part.to() == parts.getLast().to();
            float from = part.from();
            float to = part.to();
            // At the block's boundary the sprite's own line already sits in the right place.
            boolean lowInPlace = first && lowLine && from == 0;
            boolean highInPlace = last && highLine && to == 16;
            if (first && lowLine && !lowInPlace) {
                column(quads, facing, part, from, from + 1, 0, true, false);
                from++;
            }
            if (last && highLine && !highInPlace) {
                to--;
                column(quads, facing, part, to, to + 1, 15, false, true);
            }
            if (from < to) {
                column(quads, facing, part, from, to, from, lowInPlace, highInPlace);
            }
        }
    }

    /**
     * One full-height strip of a large face, from {@code from} to {@code to} along the pane.
     *
     * @param sample where on the sprite the strip starts, counted the same way as {@code from}
     */
    private void column(List<BakedQuad> quads, Direction facing, Part part, float from, float to, float sample,
            boolean lowLine, boolean highLine) {
        // Seen from the front, left is the low end on a south or west face and the high end on the others.
        boolean lowIsLeft = facing == Direction.SOUTH || facing == Direction.WEST;
        float left = lowIsLeft ? sample : 16 - sample - (to - from);
        float right = left + to - from;
        boolean connectedLeft = !(lowIsLeft ? lowLine : highLine);
        boolean connectedRight = !(lowIsLeft ? highLine : lowLine);
        // Eleven frames cover all sixteen cases once mirrored: down is up flipped, left is right flipped.
        boolean flipV = part.below() && !part.above();
        boolean flipH = connectedLeft && !connectedRight && part.above() == part.below() && !part.above();
        String name = (flipV || part.above() ? "u" : "") + (part.above() && part.below() ? "d" : "")
                + (connectedLeft && !flipH ? "l" : "") + (connectedRight || flipH ? "r" : "");
        float plane = facing.getAxisDirection() == Direction.AxisDirection.NEGATIVE ? NEAR : FAR;
        boolean alongX = facing.getAxis() == Direction.Axis.Z;
        quads.add(quad(facing, new Vector3f(alongX ? from : plane, 0, alongX ? plane : from),
                new Vector3f(alongX ? to : plane, 16, alongX ? plane : to), frames.get(name.isEmpty() ? "normal" : name),
                flipH ? 16 - left : left, flipV ? 16 : 0, flipH ? 16 - right : right, flipV ? 0 : 16));
    }

    /** Tint index 0, the one {@code ForgeweaveGlassColors} answers. */
    private static BakedQuad quad(Direction facing, Vector3f from, Vector3f to, Material.Baked frame,
            float u0, float v0, float u1, float v1) {
        Transparency transparency = frame.forceTranslucent() ? Transparency.TRANSLUCENT : frame.sprite().transparency();
        return FaceBakery.bakeQuad(ForgeweaveQuads.NO_INTERNING, from, to, new CuboidFace.UVs(u0, v0, u1, v1), Quadrant.R0,
                BakedQuad.MaterialInfo.of(frame, transparency, 0, true, 0, true), facing, BlockModelRotation.IDENTITY, null,
                ExtraFaceData.DEFAULT);
    }
}
