package dev.gkissel.forgeweave.client;

import org.joml.Matrix4f;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.Direction;
import net.minecraft.util.ARGB;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.Vec3;

import org.jspecify.annotations.Nullable;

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
public class AlloyCasterBlockEntityRenderer implements BlockEntityRenderer<AlloyCasterBlockEntity, AlloyCasterBlockEntityRenderer.State> {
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

    /** What {@link #submit} needs, captured off the block entity: no front means nothing to draw. */
    public static class State extends BlockEntityRenderState {
        AlloyLook look = AlloyLook.EMPTY;
        @Nullable Direction front;
        int light;
        float shade;
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(AlloyCasterBlockEntity caster, State state, float partialTick,
            Vec3 cameraPosition, ModelFeatureRenderer.@Nullable CrumblingOverlay breakProgress) {
        BlockEntityRenderer.super.extractRenderState(caster, state, partialTick, cameraPosition, breakProgress);
        state.look = caster.look();
        state.front = null;
        if (caster.getLevel() instanceof ClientLevel level && !state.look.equals(AlloyLook.EMPTY)) {
            state.front = caster.getBlockState().getValue(AlloyCasterBlock.FACING);
            // The block itself is solid, so the light that counts is what falls on its front.
            state.light = LevelRenderer.getLightCoords(level, caster.getBlockPos().relative(state.front));
            state.shade = level.cardinalLighting().byFace(state.front);
        }
    }

    @Override
    public void submit(State state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
        if (state.front == null) {
            return;
        }
        AlloyLook look = state.look;
        poseStack.pushPose();
        poseStack.translate(0.5F, 0.5F, 0.5F);
        poseStack.mulPose(Axis.YP.rotationDegrees(180.0F - state.front.toYRot()));
        poseStack.translate(-0.5F, -0.5F, -0.5F);
        int light = state.light;
        float shade = state.shade;
        collector.submitCustomGeometry(poseStack, RenderTypes.translucentMovingBlock(),
                (last, buffer) -> fill(look, new Face(buffer, last.pose(), light, shade)));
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

    /** The north side of the block, which {@link #submit} has turned to where the front is. */
    private record Face(VertexConsumer buffer, Matrix4f pose, int light, float shade) implements Painter {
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
            int glow = Math.max(LightCoordsUtil.block(light), fluid.getFluidType().getLightLevel(stack));
            FluidRenderUtil.quad(buffer, pose,
                    1 - right, 1 - bottom, DEPTH, sprite.getU(right), sprite.getV(bottom),
                    1 - right, 1 - top, DEPTH, sprite.getU(right), sprite.getV(top),
                    1 - left, 1 - top, DEPTH, sprite.getU(left), sprite.getV(top),
                    1 - left, 1 - bottom, DEPTH, sprite.getU(left), sprite.getV(bottom),
                    0, 0, -1, dim(FluidRenderUtil.tint(stack), shade * brightness),
                    LightCoordsUtil.pack(glow, LightCoordsUtil.sky(light)), OverlayTexture.NO_OVERLAY);
        }

        private static int dim(int color, float by) {
            return ARGB.color(ARGB.alpha(color), (int) (ARGB.red(color) * by),
                    (int) (ARGB.green(color) * by), (int) (ARGB.blue(color) * by));
        }
    }
}
