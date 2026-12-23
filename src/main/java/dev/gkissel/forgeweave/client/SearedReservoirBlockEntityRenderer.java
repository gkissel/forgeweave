package dev.gkissel.forgeweave.client;

import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import org.jspecify.annotations.Nullable;

import dev.gkissel.forgeweave.block.SearedReservoirBlockEntity;
import dev.gkissel.forgeweave.block.SmelteryStructure;

/**
 * Draws a formed Seared Reservoir's fluids inside it, ported from upstream 1.12's {@code
 * TinkerTankRenderer} (NOTICE.md). Same stacked cuboids as the smeltery ({@link
 * SmelteryControllerBlockEntityRenderer#extractFluids}), with upstream's two differences: the pool
 * reaches one block further on X and Z, into the walls, stopping {@value #WALL_INSET} short of their
 * outer faces, so it shows flush behind every seared glass pane; and it fills the interior up to the
 * ceiling rather than an open top.
 *
 * <p>Upstream also paints the bottom fluid (or water, when empty) on the controller's front face.
 * Forgeweave's controller front texture is fully opaque, so that quad would never be seen.
 */
public class SearedReservoirBlockEntityRenderer implements BlockEntityRenderer<SearedReservoirBlockEntity, SearedReservoirBlockEntityRenderer.State> {
    /** Upstream's {@code offsetToBlockEdge} of {@code 0.0625f}: one pixel inside the shell's outer face. */
    static final float WALL_INSET = 1f / 16f;

    public SearedReservoirBlockEntityRenderer(BlockEntityRendererProvider.Context context) {}

    /** What {@link #submit} needs: the pool, empty while the reservoir is unformed or dry. */
    public static class State extends BlockEntityRenderState {
        final SmelteryControllerBlockEntityRenderer.Pool pool = new SmelteryControllerBlockEntityRenderer.Pool();
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(SearedReservoirBlockEntity blockEntity, State state, float partialTick,
            Vec3 cameraPosition, ModelFeatureRenderer.@Nullable CrumblingOverlay breakProgress) {
        BlockEntityRenderer.super.extractRenderState(blockEntity, state, partialTick, cameraPosition, breakProgress);
        state.pool.layers.clear();
        SmelteryStructure structure = blockEntity.structure();
        if (structure == null || blockEntity.getLevel() == null) {
            return;
        }
        BlockPos min = structure.interiorMin();
        // Upstream lights from minPos without offsetting it: the shell can be solid, and solid blocks have light 0.
        SmelteryControllerBlockEntityRenderer.extractFluids(state.pool, blockEntity.tank(), blockEntity.getLevel(),
                blockEntity.getBlockPos(), min.offset(-1, 0, -1), structure.interiorMax().offset(1, 0, 1),
                WALL_INSET, min);
    }

    @Override
    public void submit(State state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
        SmelteryControllerBlockEntityRenderer.submitFluids(state.pool, poseStack, collector);
    }

    /** The whole shell, since the pool reaches into the walls and the controller is only one block of it. */
    @Override
    public AABB getRenderBoundingBox(SearedReservoirBlockEntity blockEntity) {
        SmelteryStructure structure = blockEntity.structure();
        return structure == null ? new AABB(blockEntity.getBlockPos()) : structure.interiorBounds().inflate(1);
    }
}
