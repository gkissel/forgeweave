package dev.gkissel.forgeweave.client;

import java.util.List;
import java.util.Set;
import java.util.function.BiConsumer;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;

import dev.gkissel.forgeweave.item.ForgeweaveItems;
import dev.gkissel.forgeweave.tool.AoeHarvest;

/**
 * {@link ScreenshotHarness}'s pictures of {@link AoePreview}, {@code aoe_<tool>_<outline|cracks>.png}:
 * an area tool aimed at the middle of a wall, then the same tool part way through mining it. The lumber
 * axe also does both while sneaking, {@code aoe_lumberaxe_sneak_*.png}, where only the aimed log may show.
 */
final class AoeHarnessCaptures {

    private record Shot(String name, Item tool, Block wall, boolean mining, boolean sneaking) {
        Shot(String name, Item tool, Block wall, boolean mining) {
            this(name, tool, wall, mining, false);
        }

        String fileName() {
            return "aoe_" + name + (sneaking ? "_sneak" : "") + (mining ? "_cracks" : "_outline");
        }
    }

    private static final List<Shot> SHOTS = List.of(
            new Shot("hammer", ForgeweaveItems.TOOL_HAMMER.get(), Blocks.STONE, false),
            new Shot("hammer", ForgeweaveItems.TOOL_HAMMER.get(), Blocks.STONE, true),
            new Shot("excavator", ForgeweaveItems.TOOL_EXCAVATOR.get(), Blocks.DIRT, false),
            new Shot("excavator", ForgeweaveItems.TOOL_EXCAVATOR.get(), Blocks.DIRT, true),
            new Shot("lumberaxe", ForgeweaveItems.TOOL_LUMBERAXE.get(), Blocks.OAK_LOG, false),
            new Shot("lumberaxe", ForgeweaveItems.TOOL_LUMBERAXE.get(), Blocks.OAK_LOG, false, true),
            new Shot("lumberaxe", ForgeweaveItems.TOOL_LUMBERAXE.get(), Blocks.OAK_LOG, true, true));

    private static final int WALL_DISTANCE = 3;
    private static final int WALL_RADIUS = 2;
    private static final int SETTLE_TICKS = 20;
    /** The crack frame waits for this destroy stage (of 0 to 9), or gives up after the timeout. */
    private static final int CRACK_STAGE = 4;
    private static final int MINING_TIMEOUT_TICKS = 200;

    private static int index;
    private static int ticks;

    /** @return whether every shot is taken */
    static boolean tick(Minecraft mc, BlockPos origin, BiConsumer<String, Object[]> failCheck) {
        Shot shot = SHOTS.get(index);
        if (ticks++ == 0) {
            stage(mc, origin, shot);
        }
        KeyMapping.set(mc.options.keyShift.getKey(), shot.sneaking());
        ScreenshotHarness.hideHud(mc, false); // vanilla skips every block outline while the GUI is hidden
        if (ticks < SETTLE_TICKS) {
            return false;
        }
        if (shot.mining()) {
            KeyMapping.set(mc.options.keyAttack.getKey(), true);
            if (mc.gameMode.getDestroyStage() < CRACK_STAGE && ticks < SETTLE_TICKS + MINING_TIMEOUT_TICKS) {
                return false;
            }
            if (mc.gameMode.getDestroyStage() < 0) {
                failCheck.accept("aoe scene check FAILED: {} never started mining", new Object[] {shot.fileName()});
            }
        }
        if (!mc.player.getMainHandItem().is(shot.tool())) {
            failCheck.accept("aoe scene check FAILED: {} holds {}", new Object[] {shot.fileName(),
                    mc.player.getMainHandItem()});
        }
        boolean serverSneaks = mc.getSingleplayerServer().getPlayerList().getPlayers().get(0).isShiftKeyDown();
        BlockPos aimed = mc.hitResult instanceof BlockHitResult hit ? hit.getBlockPos() : BlockPos.ZERO;
        int extra = AoeHarvest.plan(mc.player.getMainHandItem(), mc.player, aimed, mc.level.getBlockState(aimed), false)
                .extra().size();
        if (serverSneaks != shot.sneaking() || mc.player.isShiftKeyDown() != shot.sneaking()
                || (extra == 0) != shot.sneaking()) {
            failCheck.accept("aoe scene check FAILED: {} takes {} extra blocks, sneaking on the server: {}",
                    new Object[] {shot.fileName(), extra, serverSneaks});
        }
        ScreenshotHarness.capture(mc, shot.fileName());
        KeyMapping.set(mc.options.keyAttack.getKey(), false);
        ticks = 0;
        index++;
        return index >= SHOTS.size();
    }

    private static void stage(Minecraft mc, BlockPos origin, Shot shot) {
        var server = mc.getSingleplayerServer();
        server.execute(() -> {
            ServerPlayer player = server.getPlayerList().getPlayers().get(0);
            ServerLevel level = player.level();
            // Survival: a creative swing breaks the block on the first tick, with no cracks to see.
            player.setGameMode(shot.mining() ? GameType.SURVIVAL : GameType.CREATIVE);
            // An iron excavator takes dirt in a few ticks; fatigue holds the cracks on screen long enough.
            player.removeEffect(MobEffects.MINING_FATIGUE);
            if (shot.mining()) {
                player.addEffect(new MobEffectInstance(MobEffects.MINING_FATIGUE, MobEffectInstance.INFINITE_DURATION, 1,
                        false, false));
            }
            player.setItemInHand(InteractionHand.MAIN_HAND, ScreenshotHarness.assembleForDisplay(player, shot.tool()));
            BlockPos centre = origin.offset(0, 1, -WALL_DISTANCE);
            for (BlockPos pos : BlockPos.betweenClosed(centre.offset(-WALL_RADIUS, -1, 0),
                    centre.offset(WALL_RADIUS, 2 * WALL_RADIUS - 1, 0))) {
                level.setBlockAndUpdate(pos, shot.wall().defaultBlockState());
            }
            // Facing north at the wall's centre block, a little below eye level.
            player.teleportTo(level, origin.getX() + 0.5, origin.getY(), origin.getZ() + 0.5, Set.of(), 180.0F,
                    8.0F, false);
        });
    }

    private AoeHarnessCaptures() {}
}
