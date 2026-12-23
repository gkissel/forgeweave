package dev.gkissel.forgeweave.client;

import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;

import dev.gkissel.forgeweave.block.SearedReservoirBlockEntity;
import dev.gkissel.forgeweave.block.SmelteryStructure;

/**
 * Draws a formed Seared Reservoir's fluids inside it, ported from upstream 1.12's {@code
 * TinkerTankRenderer} (NOTICE.md). Same stacked cuboids as the smeltery ({@link
 * SmelteryControllerBlockEntityRenderer#renderFluids}), with upstream's two differences: the pool
 * reaches one block further on X and Z, into the walls, stopping {@value #WALL_INSET} short of their
 * outer faces, so it shows flush behind every seared glass pane; and it fills the interior up to the
 * ceiling rather than an open top.
 *
 * <p>Upstream also paints the bottom fluid (or water, when empty) on the controller's front face.
 * Forgeweave's controller front texture is fully opaque, so that quad would never be seen.
 */
public class SearedReservoirBlockEntityRenderer implements BlockEntityRenderer<SearedReservoirBlockEntity> {
    /** Upstream's {@code offsetToBlockEdge} of {@code 0.0625f}: one pixel inside the shell's outer face. */
    static final float WALL_INSET = 1f / 16f;

    public SearedReservoirBlockEntityRenderer(BlockEntityRendererProvider.Context context) {}

    @Override
    public void render(SearedReservoirBlockEntity blockEntity, float partialTick, PoseStack poseStack,
            MultiBufferSource bufferSource, int packedLight, int packedOverlay) {
        SmelteryStructure structure = blockEntity.structure();
        if (structure == null || blockEntity.getLevel() == null) {
            return;
        }
        BlockPos min = structure.interiorMin();
        // Upstream lights from minPos without offsetting it: the shell can be solid, and solid blocks have light 0.
        SmelteryControllerBlockEntityRenderer.renderFluids(blockEntity.tank(), blockEntity.getLevel(),
                blockEntity.getBlockPos(), min.offset(-1, 0, -1), structure.interiorMax().offset(1, 0, 1),
                WALL_INSET, min, poseStack, bufferSource, packedOverlay);
    }

    /** The whole shell, since the pool reaches into the walls and the controller is only one block of it. */
    @Override
    public AABB getRenderBoundingBox(SearedReservoirBlockEntity blockEntity) {
        SmelteryStructure structure = blockEntity.structure();
        return structure == null ? new AABB(blockEntity.getBlockPos()) : structure.interiorBounds().inflate(1);
    }
}
