package dev.gkissel.forgeweave.client.tierspread;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexFormat;

import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.Direction;

/**
 * The batches the goo is drawn in: quads with the block atlas, with and without mipmaps to match the chunk
 * layer under them. They use vanilla's own cut-out shader and nothing else.
 */
final class GooCanvas {
    /** Any pixel of the full sheet's plain body, as a share of its width and height. */
    private static final float DROP_PIXEL = 0.5F / 16.0F;

    private static final class Types extends RenderType {
        /** An old look lies exactly on the wall it covers. */
        private static final LayeringStateShard OVER_WALL = new LayeringStateShard("forgeweave_over_wall", () -> {
            RenderSystem.polygonOffset(-1.0F, -6.0F);
            RenderSystem.enablePolygonOffset();
        }, () -> {
            RenderSystem.polygonOffset(0.0F, 0.0F);
            RenderSystem.disablePolygonOffset();
        });

        /** New mortar lies in the joints of that old look. */
        private static final LayeringStateShard OVER_LOOK = new LayeringStateShard("forgeweave_over_look", () -> {
            RenderSystem.polygonOffset(-1.5F, -12.0F);
            RenderSystem.enablePolygonOffset();
        }, () -> {
            RenderSystem.polygonOffset(0.0F, 0.0F);
            RenderSystem.disablePolygonOffset();
        });

        static final RenderType MIPPED = look("forgeweave_tier_look_mipped", BLOCK_SHEET_MIPPED, OVER_WALL);
        static final RenderType PLAIN = look("forgeweave_tier_look", BLOCK_SHEET, OVER_WALL);
        static final RenderType MORTAR = look("forgeweave_tier_mortar", BLOCK_SHEET, OVER_LOOK);

        private static RenderType look(String name, TextureStateShard sheet, LayeringStateShard over) {
            return create(name, DefaultVertexFormat.BLOCK, VertexFormat.Mode.QUADS, SMALL_BUFFER_SIZE, false, false,
                    CompositeState.builder().setShaderState(RENDERTYPE_CUTOUT_SHADER).setTextureState(sheet)
                            .setLightmapState(LIGHTMAP).setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                            .setLayeringState(over).createCompositeState(false));
        }

        private Types() {
            super("", DefaultVertexFormat.BLOCK, VertexFormat.Mode.QUADS, 0, false, false, () -> {}, () -> {});
        }
    }

    /** One batch: a buffer that keeps its memory from frame to frame, and only opens when something is drawn. */
    private static final class Batch {
        private final RenderType type;
        private final ByteBufferBuilder memory = new ByteBufferBuilder(1 << 16);
        private BufferBuilder open;

        private Batch(RenderType type) {
            this.type = type;
        }

        private BufferBuilder get() {
            if (open == null) {
                open = new BufferBuilder(memory, type.mode(), type.format());
            }
            return open;
        }

        private void flush() {
            MeshData mesh = open == null ? null : open.build();
            open = null;
            if (mesh != null) {
                type.draw(mesh);
            }
        }
    }

    private final Batch mipped = new Batch(Types.MIPPED);
    private final Batch plain = new Batch(Types.PLAIN);
    private final Batch mortar = new Batch(Types.MORTAR);

    /** Where the block being drawn is, relative to the camera. */
    float x;
    float y;
    float z;

    void flush() {
        mipped.flush();
        plain.flush();
        mortar.flush();
    }

    /** Draws the block's own texture over the wall. */
    void drawLook(BlockFace face, float alpha) {
        face.draw((face.mipped ? mipped : plain).get(), x, y, z, alpha);
    }

    /** Draws some pixels of a face over its old look: its own, or those of another sheet. */
    void drawMortar(BlockFace face, int a0, int b0, int a1, int b1, TextureAtlasSprite sheet, boolean glows) {
        face.drawPart(mortar.get(), x, y, z, a0, b0, a1, b1, sheet, glows);
    }

    /** Lays a sheet of goo over the face, {@code lift} blocks thick; with its rims if {@code shades} are given. */
    void drawSheet(BlockFace face, GooSheets.Sheet sheet, float lift, float[] shades, boolean[] joined) {
        BufferBuilder out = plain.get();
        face.drawSheet(out, x, y, z, sheet.sprite(), lift);
        if (shades != null) {
            face.drawRims(out, x, y, z, sheet.sprite(), sheet.rims(), lift, shades, joined);
        }
    }

    /** The same on the next block that way: goo hanging over from this one. */
    void drawLip(BlockFace face, Direction way, GooSheets.Sheet sheet, float lift, float[] shades, boolean[] joined) {
        x += way.getStepX();
        y += way.getStepY();
        z += way.getStepZ();
        drawSheet(face, sheet, lift, shades, joined);
        x -= way.getStepX();
        y -= way.getStepY();
        z -= way.getStepZ();
    }

    /** A drop of goo or a chip of mortar, {@code wide} pixels across and {@code tall} high, its corner at the given place in the world relative to the camera. */
    void drawDrop(TextureAtlasSprite sheet, float x, float y, float z, float wide, float tall, int light) {
        BufferBuilder out = plain.get();
        float u = sheet.getU(DROP_PIXEL);
        float v = sheet.getV(DROP_PIXEL);
        for (Direction side : Direction.values()) {
            float shade = side == Direction.UP ? 1.0F : side.getAxis() == Direction.Axis.Z ? 0.8F : side == Direction.DOWN ? 0.5F : 0.65F;
            Direction across = side.getAxis() == Direction.Axis.X ? Direction.SOUTH : Direction.EAST;
            Direction along = side.getAxis() == Direction.Axis.Y ? Direction.SOUTH : Direction.UP;
            boolean turned = across.getNormal().cross(along.getNormal()).distManhattan(side.getNormal()) != 0;
            for (int i = 0; i < 4; i++) {
                int corner = turned ? 3 - i : i;
                float a = corner == 1 || corner == 2 ? 1.0F : 0.0F;
                float b = corner >= 2 ? 1.0F : 0.0F;
                float far = side.getAxisDirection() == Direction.AxisDirection.POSITIVE ? 1.0F : 0.0F;
                float px = side.getAxis() == Direction.Axis.X ? far : a;
                float py = side.getAxis() == Direction.Axis.Y ? far : b;
                float pz = side.getAxis() == Direction.Axis.Z ? far : side.getAxis() == Direction.Axis.X ? a : b;
                out.addVertex(x + px * wide / 16.0F, y + py * tall / 16.0F, z + pz * wide / 16.0F).setColor(shade, shade, shade, 1.0F).setUv(u, v)
                        .setLight(light).setNormal(side.getStepX(), side.getStepY(), side.getStepZ());
            }
        }
    }
}
