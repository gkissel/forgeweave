package dev.gkissel.forgeweave.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;

import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.Direction;
import net.minecraft.util.FastColor;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;

import net.neoforged.neoforge.fluids.FluidStack;

import dev.gkissel.forgeweave.block.AlloyCasterBlock;
import dev.gkissel.forgeweave.block.AlloyCasterBlockEntity;
import dev.gkissel.forgeweave.caster.AlloyLook;

/**
 * The fluids in the front of an Alloy Caster: one behind each tank window and the alloy in the mould. The
 * block's model has holes there and a dark plane a little further in, and these lie between the two, so
 * the press covers the mould whenever its animation brings it down.
 *
 * <p>Everything is measured in pixels of the front texture, x from the viewer's left and y from the top.
 * {@code scripts/generate_seared_tier_textures.py} cuts the holes at the same places.
 */
public class AlloyCasterBlockEntityRenderer implements BlockEntityRenderer<AlloyCasterBlockEntity> {
    /** Between the front at 0 and the model's dark plane, see {@code ForgeweaveBlockStateProvider}. */
    private static final float DEPTH = 0.01F;
    private static final int WINDOW_BOTTOM = 11;
    private static final int LEFT_X = 1;
    private static final int RIGHT_X = 13;
    private static final int SIDE_WIDTH = 2;
    private static final int TOP_X = 4;
    private static final int TOP_Y = 1;
    private static final int TOP_HEIGHT = 2;
    private static final int MOULD_X = 6;
    private static final int MOULD_Y = 10;
    private static final int MOULD_WIDTH = 4;
    /** The row above the mould shows its glow, darker than the metal itself. */
    private static final float GLOW = 0.72F;

    @Override
    public void render(AlloyCasterBlockEntity caster, float partialTick, PoseStack poseStack, MultiBufferSource buffers,
            int packedLight, int packedOverlay) {
        AlloyLook look = caster.look();
        Level level = caster.getLevel();
        if (level == null || look.equals(AlloyLook.EMPTY)) {
            return;
        }
        Direction front = caster.getBlockState().getValue(AlloyCasterBlock.FACING);
        // The block itself is solid, so the light that counts is what falls on its front.
        int light = LevelRenderer.getLightColor(level, caster.getBlockPos().relative(front));
        Face face = new Face(buffers.getBuffer(RenderType.translucent()), poseStack, light, level.getShade(front, true));

        poseStack.pushPose();
        poseStack.translate(0.5F, 0.5F, 0.5F);
        poseStack.mulPose(Axis.YP.rotationDegrees(180.0F - front.toYRot()));
        poseStack.translate(-0.5F, -0.5F, -0.5F);
        fill(look, face);
        poseStack.popPose();
    }

    /** Fills a rectangle of the front, in pixels, with a fluid. */
    interface Painter {
        void fill(Fluid fluid, int x, int y, int width, int height, float brightness);
    }

    /** Has {@code painter} draw everything {@code look} shows. The Hub's list draws the same front flat. */
    static void fill(AlloyLook look, Painter painter) {
        for (int index = 0; index < look.windows().size(); index++) {
            AlloyLook.Window window = look.windows().get(index);
            if (index == 2) {
                painter.fill(window.fluid(), TOP_X, TOP_Y, window.step(), TOP_HEIGHT, 1.0F);
            } else {
                painter.fill(window.fluid(), index == 0 ? LEFT_X : RIGHT_X, WINDOW_BOTTOM - window.step(), SIDE_WIDTH, window.step(), 1.0F);
            }
        }
        painter.fill(look.mould(), MOULD_X, MOULD_Y, MOULD_WIDTH, 1, 1.0F);
        painter.fill(look.mould(), MOULD_X, MOULD_Y - 1, MOULD_WIDTH, 1, GLOW);
    }

    /** The north side of the block, which {@link #render} has turned to where the front is. */
    private record Face(VertexConsumer buffer, PoseStack poseStack, int light, float shade)
            implements Painter {
        /** A rectangle of {@code fluid}, showing the part of its texture that a full front would show there. */
        @Override
        public void fill(Fluid fluid, int x, int y, int width, int height, float brightness) {
            if (fluid == Fluids.EMPTY || width <= 0 || height <= 0) {
                return;
            }
            FluidStack stack = new FluidStack(fluid, 1);
            TextureAtlasSprite sprite = FluidRenderUtil.stillSprite(stack);
            float left = x / 16.0F;
            float right = (x + width) / 16.0F;
            float top = y / 16.0F;
            float bottom = (y + height) / 16.0F;
            int glow = Math.max(LightTexture.block(light), fluid.getFluidType().getLightLevel(stack));
            FluidRenderUtil.quad(buffer, poseStack.last().pose(),
                    1 - right, 1 - bottom, DEPTH, sprite.getU(right), sprite.getV(bottom),
                    1 - right, 1 - top, DEPTH, sprite.getU(right), sprite.getV(top),
                    1 - left, 1 - top, DEPTH, sprite.getU(left), sprite.getV(top),
                    1 - left, 1 - bottom, DEPTH, sprite.getU(left), sprite.getV(bottom),
                    0, 0, -1, dim(FluidRenderUtil.tint(stack), shade * brightness),
                    LightTexture.pack(glow, LightTexture.sky(light)), OverlayTexture.NO_OVERLAY);
        }

        private static int dim(int color, float by) {
            return FastColor.ARGB32.color(FastColor.ARGB32.alpha(color), (int) (FastColor.ARGB32.red(color) * by),
                    (int) (FastColor.ARGB32.green(color) * by), (int) (FastColor.ARGB32.blue(color) * by));
        }
    }
}
