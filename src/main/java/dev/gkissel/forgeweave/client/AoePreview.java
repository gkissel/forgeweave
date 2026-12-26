package dev.gkissel.forgeweave.client;

import java.util.List;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.SheetedDecalTextureGenerator;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.resources.model.ModelBakery;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderHighlightEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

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

    /** Vanilla's own hit outline colour: {@code LevelRenderer#renderHitOutline}. */
    private static final float OUTLINE_ALPHA = 0.4F;

    private record Key(long gameTime, BlockPos origin, ItemStack tool, boolean veinKeyHeld, boolean sneaking,
            float yaw) {}

    private static Key cachedKey;
    private static List<BlockPos> cachedBlocks = List.of();

    @SubscribeEvent
    static void onHighlight(RenderHighlightEvent.Block event) {
        Minecraft mc = Minecraft.getInstance();
        BlockHitResult target = event.getTarget();
        List<BlockPos> blocks = extraBlocks(mc, target);
        if (blocks.isEmpty()) {
            return;
        }
        Vec3 camera = event.getCamera().getPosition();
        VertexConsumer lines = event.getMultiBufferSource().getBuffer(RenderType.lines());
        CollisionContext context = CollisionContext.of(event.getCamera().getEntity());
        for (BlockPos pos : blocks) {
            BlockState state = mc.level.getBlockState(pos);
            LevelRenderer.renderVoxelShape(event.getPoseStack(), lines, state.getShape(mc.level, pos, context),
                    pos.getX() - camera.x, pos.getY() - camera.y, pos.getZ() - camera.z,
                    0.0F, 0.0F, 0.0F, OUTLINE_ALPHA, true);
        }
    }

    /**
     * {@code AFTER_BLOCK_ENTITIES} fires just before vanilla draws its own crumbling pass, with the
     * same pose stack, and vanilla ends the crumbling buffer right after: these cracks go out with it.
     */
    @SubscribeEvent
    static void onRenderStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        MultiPlayerGameMode gameMode = mc.gameMode;
        if (gameMode == null || !gameMode.isDestroying() || !(mc.hitResult instanceof BlockHitResult target)
                || target.getType() != HitResult.Type.BLOCK) {
            return;
        }
        int stage = gameMode.getDestroyStage();
        if (stage < 0) {
            return;
        }
        List<BlockPos> blocks = extraBlocks(mc, target);
        if (blocks.isEmpty()) {
            return;
        }
        Vec3 camera = event.getCamera().getPosition();
        PoseStack poses = event.getPoseStack();
        VertexConsumer crumbling = mc.renderBuffers().crumblingBufferSource()
                .getBuffer(ModelBakery.DESTROY_TYPES.get(stage));
        for (BlockPos pos : blocks) {
            poses.pushPose();
            poses.translate(pos.getX() - camera.x, pos.getY() - camera.y, pos.getZ() - camera.z);
            VertexConsumer decal = new SheetedDecalTextureGenerator(crumbling, poses.last(), 1.0F);
            mc.getBlockRenderer().renderBreakingTexture(mc.level.getBlockState(pos), pos, mc.level, poses, decal);
            poses.popPose();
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
