package dev.gkissel.forgeweave.client;

import java.util.ArrayList;
import java.util.List;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.ShapeRenderer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.BlockBreakingRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.util.ARGB;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ExtractBlockOutlineRenderStateEvent;
import net.neoforged.neoforge.client.event.ExtractLevelRenderStateEvent;

import dev.gkissel.forgeweave.tool.AoeHarvest;

/**
 * Draws the selection outline on every extra block an area tool will break, and the break cracks on
 * them while mining: upstream 1.12's {@code RenderEvents#renderExtraBlockBreak}, laid out the way
 * upstream 1.20's {@code ToolRenderEvents} adapts it to the modern render events (NOTICE.md).
 *
 * <p>The blocks come from {@link AoeHarvest#plan}, the same call the server breaks with, so what is
 * drawn is what goes. One difference from 1.12: a lumber axe aimed at a tree outlines the trunk it
 * will fell, because that is what Forgeweave's break takes, where 1.12 drew its plain 3x3 box.
 *
 * <p>The plan is worked out at most once per client tick per target, and both events reuse it.
 */
@EventBusSubscriber(modid = "forgeweave", value = Dist.CLIENT)
public final class AoePreview {

    /** Vanilla's own hit outline colours and width, from {@code LevelRenderer#renderBlockOutline}. */
    private static final int OUTLINE_COLOR = ARGB.black(102);
    private static final int HIGH_CONTRAST_COLOR = 0xFF57FFE1;
    private static final int HIGH_CONTRAST_BACKING_COLOR = 0xFF000000;
    private static final float HIGH_CONTRAST_BACKING_WIDTH = 7.0F;

    private record Outline(BlockPos pos, VoxelShape shape) {}

    private record Key(long gameTime, BlockPos origin, ItemStack tool, boolean veinKeyHeld, boolean sneaking,
            float yaw) {}

    private static Key cachedKey;
    private static List<BlockPos> cachedBlocks = List.of();

    @SubscribeEvent
    static void onExtractOutline(ExtractBlockOutlineRenderStateEvent event) {
        List<BlockPos> blocks = extraBlocks(Minecraft.getInstance(), event.getHitResult());
        if (blocks.isEmpty()) {
            return;
        }
        List<Outline> outlines = new ArrayList<>(blocks.size());
        for (BlockPos pos : blocks) {
            outlines.add(new Outline(pos, event.getLevel().getBlockState(pos)
                    .getShape(event.getLevel(), pos, event.getCollisionContext())));
        }
        event.addCustomRenderer((state, buffers, poses, translucentPass, levelState) -> {
            // The hook runs in both passes; vanilla draws its own outline only in the matching one.
            if (state.isTranslucent() == translucentPass) {
                Vec3 camera = levelState.cameraRenderState.pos;
                if (state.highContrast()) {
                    drawOutlines(outlines, poses, buffers.getBuffer(RenderTypes.secondaryBlockOutline()), camera,
                            HIGH_CONTRAST_BACKING_COLOR, HIGH_CONTRAST_BACKING_WIDTH);
                }
                drawOutlines(outlines, poses, buffers.getBuffer(RenderTypes.lines()), camera,
                        state.highContrast() ? HIGH_CONTRAST_COLOR : OUTLINE_COLOR,
                        Minecraft.getInstance().gameRenderer.getGameRenderState().windowRenderState.appropriateLineWidth);
            }
            return false;
        });
    }

    private static void drawOutlines(List<Outline> outlines, PoseStack poses, VertexConsumer lines, Vec3 camera,
            int color, float width) {
        for (Outline outline : outlines) {
            BlockPos pos = outline.pos();
            ShapeRenderer.renderShape(poses, lines, outline.shape(),
                    pos.getX() - camera.x, pos.getY() - camera.y, pos.getZ() - camera.z, color, width);
        }
    }

    /** Adds the extra blocks to vanilla's own list of cracking blocks, so vanilla draws them with the rest. */
    @SubscribeEvent
    static void onExtractLevel(ExtractLevelRenderStateEvent event) {
        Minecraft mc = Minecraft.getInstance();
        MultiPlayerGameMode gameMode = mc.gameMode;
        if (gameMode == null || !gameMode.isDestroying() || !(mc.hitResult instanceof BlockHitResult target)) {
            return;
        }
        int stage = gameMode.getDestroyStage();
        if (stage < 0) {
            return;
        }
        for (BlockPos pos : extraBlocks(mc, target)) {
            event.getRenderState().blockBreakingRenderStates.add(
                    new BlockBreakingRenderState(pos, event.getLevel().getBlockState(pos), stage));
        }
    }

    private static List<BlockPos> extraBlocks(Minecraft mc, BlockHitResult target) {
        LocalPlayer player = mc.player;
        ClientLevel level = mc.level;
        if (player == null || level == null || target.getType() != HitResult.Type.BLOCK) {
            return List.of();
        }
        ItemStack tool = player.getMainHandItem();
        BlockPos origin = target.getBlockPos();
        boolean vein = VeinmineKeyMapping.KEY.isDown();
        Key key = new Key(level.getGameTime(), origin, tool, vein, player.isShiftKeyDown(), player.getYRot());
        if (!key.equals(cachedKey)) {
            cachedKey = key;
            cachedBlocks = AoeHarvest.plan(tool, player, origin, level.getBlockState(origin), vein).extra();
        }
        return cachedBlocks;
    }

    private AoePreview() {}
}
