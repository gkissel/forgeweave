package dev.gkissel.forgeweave.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.FaceAttachedHorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.phys.Vec3;

import org.jspecify.annotations.Nullable;

import dev.gkissel.forgeweave.block.DryingRackBlock;
import dev.gkissel.forgeweave.block.DryingRackBlockEntity;
import dev.gkissel.forgeweave.config.ForgeweaveClientConfig;

/**
 * Draws the one item hanging on a Drying Rack, upstream 1.12's {@code TileItemRack#setInventoryDisplay}:
 * an item stands upright under the bar at 0.875 scale, a block shrinks to half size, and on a wall
 * rack the item moves 6 pixels toward the wall so it hangs from the bar there. The item turns with
 * the rack, so its face runs along the bar. Like the table renderers it obeys
 * {@link ForgeweaveClientConfig#RENDER_TABLE_ITEMS}, upstream's {@code renderTableItems}.
 */
public class DryingRackBlockEntityRenderer
        implements BlockEntityRenderer<DryingRackBlockEntity, DryingRackBlockEntityRenderer.State> {
    static final float ITEM_SCALE = 0.875f;
    static final float BLOCK_SCALE = 0.5f;
    /** Item centre height: its top just above the bar's middle, so it reads as hanging from it. */
    static final float ITEM_CENTER_Y = 13f / 32f;
    static final float BLOCK_CENTER_Y = 0.5f;
    /** Upstream's {@code item.z += 6 / 16f} for wall racks: the bar runs along the wall. */
    static final float WALL_OFFSET = 6f / 16f;

    /** The hanging item resolved at extract time, as 26.1 block entity renderers draw later. */
    public static class State extends BlockEntityRenderState {
        final ItemStackRenderState item = new ItemStackRenderState();
        int quarterTurns;
        boolean wall;
        boolean block;
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(DryingRackBlockEntity rack, State state, float partialTick, Vec3 cameraPosition,
            ModelFeatureRenderer.@Nullable CrumblingOverlay breakProgress) {
        BlockEntityRenderer.super.extractRenderState(rack, state, partialTick, cameraPosition, breakProgress);
        state.item.clear();
        ItemStack stack = rack.displayed();
        if (stack.isEmpty() || !ForgeweaveClientConfig.RENDER_TABLE_ITEMS.get()) {
            return;
        }
        BlockState blockState = rack.getBlockState();
        Direction facing = blockState.getValue(FaceAttachedHorizontalDirectionalBlock.FACING);
        state.quarterTurns = DryingRackBlock.quarterTurns(facing);
        state.wall = blockState.getValue(FaceAttachedHorizontalDirectionalBlock.FACE) == AttachFace.WALL;
        state.block = stack.getItem() instanceof BlockItem;
        Minecraft.getInstance().getItemModelResolver().updateForTopItem(state.item, stack, ItemDisplayContext.NONE,
                rack.getLevel(), null, (int) rack.getBlockPos().asLong());
    }

    @Override
    public void submit(State state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
        if (state.item.isEmpty()) {
            return;
        }
        float scale = state.block ? BLOCK_SCALE : ITEM_SCALE;
        poseStack.pushPose();
        poseStack.translate(0.5f, state.block ? BLOCK_CENTER_Y : ITEM_CENTER_Y, 0.5f);
        // Same turn the blockstate gives the bar: north is unrotated, then clockwise from above.
        poseStack.mulPose(Axis.YP.rotationDegrees(-state.quarterTurns * 90f));
        if (state.wall) {
            poseStack.translate(0f, 0f, WALL_OFFSET);
        }
        poseStack.scale(scale, scale, scale);
        state.item.submit(poseStack, collector, state.lightCoords, OverlayTexture.NO_OVERLAY, 0);
        poseStack.popPose();
    }
}
