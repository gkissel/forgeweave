package dev.gkissel.forgeweave.client.tierspread;

import java.util.Arrays;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.Direction;
import net.minecraft.util.ARGB;

/**
 * What the change draws in a frame: quads with the block atlas, solid ones and see-through ones. They go out
 * the way vanilla draws a block that a piston moves, so there is no pipeline of our own that another renderer
 * would have to know.
 */
final class MortarCanvas {
    /** An old look lies exactly on the wall it covers, and new mortar and hot bricks on that: each a hair nearer to the camera. */
    private static final float OVER_WALL = 0.9995F;
    private static final float OVER_LOOK = 0.999F;
    /** Any pixel of the metal, as a share of the sheet's width and height. */
    private static final float DROP_PIXEL = 0.5F / 16.0F;

    /** Vertices kept until the renderer asks for them. */
    static final class Mesh {
        private static final int FLOATS = 5;
        private static final int INTS = 3;
        private float[] floats = new float[FLOATS * 1024];
        private int[] ints = new int[INTS * 1024];
        private int size;
        /** What positions relative to the camera are multiplied by. */
        private float nudge = 1.0F;

        void vertex(float x, float y, float z, int argb, float u, float v, int light, Direction side) {
            if ((size + 1) * FLOATS > floats.length) {
                floats = Arrays.copyOf(floats, floats.length * 2);
                ints = Arrays.copyOf(ints, ints.length * 2);
            }
            int f = size * FLOATS;
            floats[f] = x * nudge;
            floats[f + 1] = y * nudge;
            floats[f + 2] = z * nudge;
            floats[f + 3] = u;
            floats[f + 4] = v;
            int i = size * INTS;
            ints[i] = argb;
            ints[i + 1] = light;
            ints[i + 2] = side.ordinal();
            size++;
        }

        private void write(PoseStack.Pose pose, VertexConsumer out) {
            for (int n = 0; n < size; n++) {
                int f = n * FLOATS;
                int i = n * INTS;
                Direction side = SIDES[ints[i + 2]];
                out.addVertex(pose, floats[f], floats[f + 1], floats[f + 2]).setColor(ints[i]).setUv(floats[f + 3], floats[f + 4])
                        .setOverlay(OverlayTexture.NO_OVERLAY).setLight(ints[i + 1])
                        .setNormal(pose, side.getStepX(), side.getStepY(), side.getStepZ());
            }
        }
    }

    private static final Direction[] SIDES = Direction.values();

    /** New every frame: a renderer may draw it later than this one is filled, or twice. */
    private Mesh solid = new Mesh();
    private Mesh through = new Mesh();

    /** Where the block being drawn is, relative to the camera. */
    float x;
    float y;
    float z;

    void submit(SubmitNodeCollector to, PoseStack poses) {
        Mesh full = solid;
        Mesh clear = through;
        if (full.size > 0) {
            solid = new Mesh();
            to.submitCustomGeometry(poses, RenderTypes.cutoutMovingBlock(), full::write);
        }
        if (clear.size > 0) {
            through = new Mesh();
            to.submitCustomGeometry(poses, RenderTypes.translucentMovingBlock(), clear::write);
        }
    }

    /** Draws the block's own texture over the wall. */
    void drawLook(BlockFace face, float alpha) {
        Mesh out = alpha < 1.0F ? through : solid;
        out.nudge = OVER_WALL;
        face.draw(out, x, y, z, alpha);
    }

    /** Draws some pixels of a face over its old look: its own, or those of another sheet, which may be {@code clear}. */
    void drawMortar(BlockFace face, int a0, int b0, int a1, int b1, TextureAtlasSprite sheet, boolean glows, boolean clear) {
        Mesh out = clear ? through : solid;
        out.nudge = OVER_LOOK;
        face.drawPart(out, x, y, z, a0, b0, a1, b1, sheet, glows);
    }

    /** A spark or a drip, {@code wide} pixels across and {@code tall} high, its corner at the given place in the world relative to the camera. */
    void drawDrop(TextureAtlasSprite sheet, float x, float y, float z, float wide, float tall, int light) {
        Mesh out = solid;
        out.nudge = 1.0F;
        float u = sheet.getU(DROP_PIXEL);
        float v = sheet.getV(DROP_PIXEL);
        for (Direction side : Direction.values()) {
            float shade = side == Direction.UP ? 1.0F : side.getAxis() == Direction.Axis.Z ? 0.8F : side == Direction.DOWN ? 0.5F : 0.65F;
            Direction across = side.getAxis() == Direction.Axis.X ? Direction.SOUTH : Direction.EAST;
            Direction along = side.getAxis() == Direction.Axis.Y ? Direction.SOUTH : Direction.UP;
            boolean turned = across.getUnitVec3i().cross(along.getUnitVec3i()).distManhattan(side.getUnitVec3i()) != 0;
            for (int i = 0; i < 4; i++) {
                int corner = turned ? 3 - i : i;
                float a = corner == 1 || corner == 2 ? 1.0F : 0.0F;
                float b = corner >= 2 ? 1.0F : 0.0F;
                float far = side.getAxisDirection() == Direction.AxisDirection.POSITIVE ? 1.0F : 0.0F;
                float px = side.getAxis() == Direction.Axis.X ? far : a;
                float py = side.getAxis() == Direction.Axis.Y ? far : b;
                float pz = side.getAxis() == Direction.Axis.Z ? far : side.getAxis() == Direction.Axis.X ? a : b;
                out.vertex(x + px * wide / 16.0F, y + py * tall / 16.0F, z + pz * wide / 16.0F,
                        ARGB.colorFromFloat(1.0F, shade, shade, shade), u, v, light, side);
            }
        }
    }
}
