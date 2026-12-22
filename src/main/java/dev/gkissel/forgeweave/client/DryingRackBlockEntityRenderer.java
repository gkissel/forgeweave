package dev.gkissel.forgeweave.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.core.Direction;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.FaceAttachedHorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;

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
public class DryingRackBlockEntityRenderer implements BlockEntityRenderer<DryingRackBlockEntity> {
    static final float ITEM_SCALE = 0.875f;
    static final float BLOCK_SCALE = 0.5f;
    /** Item centre height: its top just above the bar's middle, so it reads as hanging from it. */
    static final float ITEM_CENTER_Y = 13f / 32f;
    static final float BLOCK_CENTER_Y = 0.5f;
    /** Upstream's {@code item.z += 6 / 16f} for wall racks: the bar runs along the wall. */
    static final float WALL_OFFSET = 6f / 16f;

    @Override
    public void render(DryingRackBlockEntity rack, float partialTick, PoseStack poseStack, MultiBufferSource buffers,
            int packedLight, int packedOverlay) {
        ItemStack stack = rack.displayed();
        if (stack.isEmpty() || !ForgeweaveClientConfig.RENDER_TABLE_ITEMS.get()) {
            return;
        }
        BlockState state = rack.getBlockState();
        Direction facing = state.getValue(FaceAttachedHorizontalDirectionalBlock.FACING);
        boolean wall = state.getValue(FaceAttachedHorizontalDirectionalBlock.FACE) == AttachFace.WALL;
        boolean block = stack.getItem() instanceof BlockItem;
        float scale = block ? BLOCK_SCALE : ITEM_SCALE;

        poseStack.pushPose();
        poseStack.translate(0.5f, block ? BLOCK_CENTER_Y : ITEM_CENTER_Y, 0.5f);
        // Same turn the blockstate gives the bar: north is unrotated, then clockwise from above.
        poseStack.mulPose(Axis.YP.rotationDegrees(-DryingRackBlock.quarterTurns(facing) * 90f));
        if (wall) {
            poseStack.translate(0f, 0f, WALL_OFFSET);
        }
        poseStack.scale(scale, scale, scale);
        Minecraft.getInstance().getItemRenderer().renderStatic(stack, ItemDisplayContext.NONE, packedLight,
                packedOverlay, poseStack, buffers, rack.getLevel(), (int) rack.getBlockPos().asLong());
        poseStack.popPose();
    }
}
