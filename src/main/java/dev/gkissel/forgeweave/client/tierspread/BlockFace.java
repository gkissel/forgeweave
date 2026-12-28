package dev.gkissel.forgeweave.client.tierspread;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;

import net.neoforged.neoforge.client.model.data.ModelData;

/**
 * One visible quad of a block as the world draws it, with its texture, light and shade. The quads come from
 * vanilla's own block renderer, so a face drawn from here matches the wall under it.
 *
 * <p>{@code a} runs along the face (X, or Z on a face that looks along X) and {@code b} up it (Y, or Z on
 * a floor or ceiling), both in sixteenths of a block.
 */
final class BlockFace {
    private static final int CORNERS = 4;
    static final int SIDE = 16;

    final Direction side;
    /** Whether the chunk draws this block's textures with mipmaps. */
    final boolean mipped;
    /** Where the face lies along the axis it looks along, in blocks. */
    final float depth;
    final float a0;
    final float b0;
    final float a1;
    final float b1;
    /** Which corner each of the quad's four vertices is: 1 for the high end of a, 2 for the high end of b. */
    private final int[] order = new int[CORNERS];
    private final TextureAtlasSprite sprite;
    private final float[][] rgb = new float[CORNERS][];
    private final float[] u = new float[CORNERS];
    private final float[] v = new float[CORNERS];
    private final int[] light = new int[CORNERS];
    private BlockFace(BakedQuad quad, float[] shade, float red, float green, float blue, int[] lights, boolean mipped,
            float[] pa, float[] pb, float depth) {
        this.side = quad.getDirection();
        this.sprite = quad.getSprite();
        this.mipped = mipped;
        this.depth = depth;
        a0 = Math.min(Math.min(pa[0], pa[1]), pa[2]);
        a1 = Math.max(Math.max(pa[0], pa[1]), pa[2]);
        b0 = Math.min(Math.min(pb[0], pb[1]), pb[2]);
        b1 = Math.max(Math.max(pb[0], pb[1]), pb[2]);
        int[] data = quad.getVertices();
        for (int i = 0; i < CORNERS; i++) {
            int corner = (near(pa[i], a1) ? 1 : 0) | (near(pb[i], b1) ? 2 : 0);
            order[i] = corner;
            int color = data[i * 8 + 3];
            rgb[corner] = new float[] {(color & 255) / 255.0F * shade[i] * red,
                    (color >> 8 & 255) / 255.0F * shade[i] * green, (color >> 16 & 255) / 255.0F * shade[i] * blue};
            u[corner] = Float.intBitsToFloat(data[i * 8 + 4]);
            v[corner] = Float.intBitsToFloat(data[i * 8 + 5]);
            light[corner] = lights[i];
        }
    }

    private static boolean near(float a, float b) {
        return Math.abs(a - b) < 0.02F;
    }

    /** Whether this is one whole side of a full block, and not a part of something smaller like a faucet. */
    boolean isWholeSide() {
        return a1 - a0 > 15.9F && b1 - b0 > 15.9F && (depth < 0.001F || depth > 0.999F);
    }

    /** Whether a camera at this place, relative to the block's own corner, is in front of the face. */
    boolean facing(double x, double y, double z) {
        double along = switch (side.getAxis()) {
            case X -> x;
            case Y -> y;
            case Z -> z;
        };
        return side.getAxisDirection() == Direction.AxisDirection.POSITIVE ? along > depth : along < depth;
    }

    float x(float a, float b, float lift) {
        return side.getAxis() == Direction.Axis.X ? depth + lift * side.getStepX() : a / 16.0F;
    }

    float y(float a, float b, float lift) {
        return side.getAxis() == Direction.Axis.Y ? depth + lift * side.getStepY() : b / 16.0F;
    }

    float z(float a, float b, float lift) {
        return switch (side.getAxis()) {
            case X -> a / 16.0F;
            case Y -> b / 16.0F;
            case Z -> depth + lift * side.getStepZ();
        };
    }

    /** Draws the block's own texture on it. */
    void draw(VertexConsumer out, float x, float y, float z, float alpha) {
        for (int corner : order) {
            float a = (corner & 1) != 0 ? a1 : a0;
            float b = (corner & 2) != 0 ? b1 : b0;
            out.addVertex(x + x(a, b, 0.0F), y + y(a, b, 0.0F), z + z(a, b, 0.0F))
                    .setColor(rgb[corner][0], rgb[corner][1], rgb[corner][2], alpha)
                    .setUv(u[corner], v[corner])
                    .setLight(light[corner])
                    .setNormal(side.getStepX(), side.getStepY(), side.getStepZ());
        }
    }

    /** The block texture on it, by name. */
    ResourceLocation texture() {
        return sprite.contents().name();
    }

    /**
     * Which pixel ({@code y * 16 + x}) of the face's texture lies on each cell of the block's side
     * ({@code b * 16 + a}), or -1 where the face does not reach.
     */
    int[] pixels() {
        int[] cells = new int[SIDE * SIDE];
        Arrays.fill(cells, -1);
        for (int b = 0; b < SIDE; b++) {
            for (int a = 0; a < SIDE; a++) {
                if (a + 0.5F < a0 || a + 0.5F > a1 || b + 0.5F < b0 || b + 0.5F > b1) {
                    continue;
                }
                float fa = (a + 0.5F - a0) / (a1 - a0);
                float fb = (b + 0.5F - b0) / (b1 - b0);
                int x = Math.clamp((int) (sprite.getUOffset(mix(u, fa, fb)) * SIDE), 0, SIDE - 1);
                int y = Math.clamp((int) (sprite.getVOffset(mix(v, fa, fb)) * SIDE), 0, SIDE - 1);
                cells[b * SIDE + a] = y * SIDE + x;
            }
        }
        return cells;
    }

    private static float mix(float[] corners, float fa, float fb) {
        return (corners[0] * (1 - fa) + corners[1] * fa) * (1 - fb) + (corners[2] * (1 - fa) + corners[3] * fa) * fb;
    }

    /**
     * Draws the pixels from {@code (ra0, rb0)} to {@code (ra1, rb1)}, with the block's own texture or with the
     * same pixels of a sheet that lies on the block as that texture does. What {@code glows} is lit like a lamp's own face.
     */
    void drawPart(VertexConsumer out, float x, float y, float z, float ra0, float rb0, float ra1, float rb1, TextureAtlasSprite sheet, boolean glows) {
        ra0 = Math.max(ra0, a0);
        rb0 = Math.max(rb0, b0);
        ra1 = Math.min(ra1, a1);
        rb1 = Math.min(rb1, b1);
        if (ra0 >= ra1 || rb0 >= rb1) {
            return;
        }
        for (int corner : order) {
            float a = (corner & 1) != 0 ? ra1 : ra0;
            float b = (corner & 2) != 0 ? rb1 : rb0;
            float fa = (a - a0) / (a1 - a0);
            float fb = (b - b0) / (b1 - b0);
            float w00 = (1 - fa) * (1 - fb);
            float w01 = fa * (1 - fb);
            float w10 = (1 - fa) * fb;
            float w11 = fa * fb;
            out.addVertex(x + x(a, b, 0.0F), y + y(a, b, 0.0F), z + z(a, b, 0.0F))
                    .setColor(rgb[0][0] * w00 + rgb[1][0] * w01 + rgb[2][0] * w10 + rgb[3][0] * w11,
                            rgb[0][1] * w00 + rgb[1][1] * w01 + rgb[2][1] * w10 + rgb[3][1] * w11,
                            rgb[0][2] * w00 + rgb[1][2] * w01 + rgb[2][2] * w10 + rgb[3][2] * w11, 1.0F)
                    .setUv(sheet == null ? mix(u, fa, fb) : sheet.getU(sprite.getUOffset(mix(u, fa, fb))),
                            sheet == null ? mix(v, fa, fb) : sheet.getV(sprite.getVOffset(mix(v, fa, fb))))
                    .setLight(glows ? light(w00, w01, w10, w11) & 0xFFFF0000 | LightTexture.FULL_BLOCK : light(w00, w01, w10, w11))
                    .setNormal(side.getStepX(), side.getStepY(), side.getStepZ());
        }
    }

    private int light(float w00, float w01, float w10, float w11) {
        float block = (light[0] & 0xFFFF) * w00 + (light[1] & 0xFFFF) * w01 + (light[2] & 0xFFFF) * w10 + (light[3] & 0xFFFF) * w11;
        float sky = (light[0] >>> 16) * w00 + (light[1] >>> 16) * w01 + (light[2] >>> 16) * w10 + (light[3] >>> 16) * w11;
        return Math.round(block) | Math.round(sky) << 16;
    }

    /** Every quad of {@code state} at {@code pos} that nothing covers, lit as it is right now. */
    static BlockFace[] capture(ClientLevel level, BlockPos pos, BlockState state) {
        BlockRenderDispatcher blocks = Minecraft.getInstance().getBlockRenderer();
        BakedModel model = blocks.getBlockModel(state);
        ModelData data = model.getModelData(level, pos, state, level.getModelData(pos));
        long seed = state.getSeed(pos);
        RandomSource random = RandomSource.create(seed);
        Collector out = new Collector();
        for (RenderType type : model.getRenderTypes(state, random, data)) {
            out.mipped = type != RenderType.cutout() && type != RenderType.translucent();
            blocks.getModelRenderer().tesselateBlock(level, model, state, pos, new PoseStack(), out, true, random, seed,
                    0, data, type);
        }
        return out.faces.toArray(BlockFace[]::new);
    }

    /** Takes whole quads from vanilla's block renderer and never sees a single vertex. */
    static final class Collector implements VertexConsumer {
        final List<BlockFace> faces = new ArrayList<>();
        boolean mipped;

        @Override
        public void putBulkData(PoseStack.Pose pose, BakedQuad quad, float[] brightness, float red, float green, float blue,
                float alpha, int[] lightmap, int packedOverlay, boolean readAlpha) {
            float[] pa = new float[CORNERS];
            float[] pb = new float[CORNERS];
            float[] depth = new float[CORNERS];
            int[] data = quad.getVertices();
            for (int i = 0; i < CORNERS; i++) {
                float x = Float.intBitsToFloat(data[i * 8]);
                float y = Float.intBitsToFloat(data[i * 8 + 1]);
                float z = Float.intBitsToFloat(data[i * 8 + 2]);
                Direction.Axis axis = quad.getDirection().getAxis();
                pa[i] = (axis == Direction.Axis.X ? z : x) * 16.0F;
                pb[i] = (axis == Direction.Axis.Y ? z : y) * 16.0F;
                depth[i] = axis == Direction.Axis.X ? x : axis == Direction.Axis.Y ? y : z;
            }
            if (isUprightRectangle(pa, pb, depth)) {
                faces.add(new BlockFace(quad, brightness, red, green, blue, lightmap, mipped, pa, pb, depth[0]));
            }
        }

        /** A tilted or skewed quad has no place on the pixel grid. It is left out, and just changes at once. */
        private static boolean isUprightRectangle(float[] pa, float[] pb, float[] depth) {
            for (int i = 0; i < CORNERS; i++) {
                int next = (i + 1) % CORNERS;
                if (Math.abs(depth[i] - depth[0]) > 0.001F || near(pa[i], pa[next]) == near(pb[i], pb[next])) {
                    return false;
                }
            }
            return true;
        }

        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            return this;
        }

        @Override
        public VertexConsumer setColor(int red, int green, int blue, int alpha) {
            return this;
        }

        @Override
        public VertexConsumer setUv(float u, float v) {
            return this;
        }

        @Override
        public VertexConsumer setUv1(int u, int v) {
            return this;
        }

        @Override
        public VertexConsumer setUv2(int u, int v) {
            return this;
        }

        @Override
        public VertexConsumer setNormal(float x, float y, float z) {
            return this;
        }
    }
}
