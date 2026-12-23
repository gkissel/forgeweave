package dev.gkissel.forgeweave.client;

import java.util.List;
import java.util.Set;
import java.util.function.BiConsumer;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.StairBlock;

import dev.gkissel.forgeweave.block.ForgeweaveBlocks;
import dev.gkissel.forgeweave.item.ForgeweaveCreativeTab;

/**
 * {@link ScreenshotHarness}'s brownstone pictures, {@code -PharnessBrownstoneOnly}: the 12 blocks, 12
 * slabs and 12 stairs laid out in three rows in front of the player, seen from above and from a low
 * corner, then the Gadgets tab they are filed under.
 */
final class BrownstoneHarnessCaptures {

    /** A camera position relative to the scene's origin and where it looks. */
    private record View(String fileName, double x, double y, double z, float yaw, float pitch) {}

    private static final List<View> VIEWS = List.of(
            new View("brownstone_world_overview", 0.5, 7.0, -3.0, 0.0F, 50.0F),
            new View("brownstone_world_low", -8.0, 2.5, 0.0, -50.0F, 15.0F),
            new View("brownstone_world_close", 0.5, 2.0, 1.5, 0.0F, 30.0F));
    private static final int SETTLE_TICKS = 40;

    private static int index;
    private static int ticks;

    /** @return whether every shot is taken */
    static boolean tick(Minecraft mc, BlockPos origin, BiConsumer<String, Object[]> failCheck) {
        if (index == 0 && ticks == 0) {
            place(mc, origin);
        }
        if (index < VIEWS.size()) {
            View view = VIEWS.get(index);
            if (ticks++ == 0) {
                teleport(mc, origin, view);
            }
            ScreenshotHarness.hideHud(mc, true);
            if (ticks < SETTLE_TICKS) {
                return false;
            }
            BlockPos first = origin.offset(-6, 0, 4);
            if (!mc.level.getBlockState(first).is(ForgeweaveBlocks.BROWNSTONE_SMOOTH.block().get())) {
                failCheck.accept("brownstone scene check FAILED: {} has {}", new Object[] {first, mc.level.getBlockState(first)});
            }
            ScreenshotHarness.capture(mc, view.fileName());
            ticks = 0;
            index++;
            return false;
        }
        if (ticks++ == 0) {
            ScreenshotHarness.hideHud(mc, false);
            List<?> tabs = HarnessChecks.forgeweaveTabs();
            HarnessChecks.showCreativeTab(mc, tabs.indexOf(ForgeweaveCreativeTab.GADGETS.get()));
            return false;
        }
        if (ticks < SETTLE_TICKS) {
            return false;
        }
        ScreenshotHarness.capture(mc, "brownstone_creative_tab");
        mc.gui.screen().onClose();
        return true;
    }

    /** Row 1 the blocks, row 2 the slabs, row 3 the stairs facing away, all in BrownstoneType order. */
    private static void place(Minecraft mc, BlockPos origin) {
        var server = mc.getSingleplayerServer();
        server.execute(() -> {
            var level = server.getPlayerList().getPlayers().get(0).level();
            for (int i = 0; i < ForgeweaveBlocks.BROWNSTONE.size(); i++) {
                ForgeweaveBlocks.Brownstone brownstone = ForgeweaveBlocks.BROWNSTONE.get(i);
                BlockPos column = origin.offset(i - 6, 0, 4);
                level.setBlockAndUpdate(column, brownstone.block().get().defaultBlockState());
                level.setBlockAndUpdate(column.south(2), brownstone.slab().get().defaultBlockState());
                level.setBlockAndUpdate(column.south(4), brownstone.stairs().get().defaultBlockState()
                        .setValue(StairBlock.FACING, Direction.SOUTH));
            }
        });
    }

    private static void teleport(Minecraft mc, BlockPos origin, View view) {
        var server = mc.getSingleplayerServer();
        server.execute(() -> {
            ServerPlayer player = server.getPlayerList().getPlayers().get(0);
            player.getAbilities().flying = true;
            player.onUpdateAbilities();
            player.teleportTo(player.level(), origin.getX() + view.x(), origin.getY() + view.y(),
                    origin.getZ() + view.z(), Set.of(), view.yaw(), view.pitch(), false);
        });
    }

    private BrownstoneHarnessCaptures() {}
}
