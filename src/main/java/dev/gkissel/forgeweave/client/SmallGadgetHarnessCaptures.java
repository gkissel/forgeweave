package dev.gkissel.forgeweave.client;

import java.util.List;
import java.util.function.BiConsumer;

import net.minecraft.client.Minecraft;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.WallTorchBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import dev.gkissel.forgeweave.block.ForgeweaveBlocks;
import dev.gkissel.forgeweave.block.PunjiBlock;
import dev.gkissel.forgeweave.item.ForgeweaveCreativeTab;

/**
 * {@link ScreenshotHarness}'s pictures of the small gadgets placed in the world,
 * {@code small_gadgets_<angle>.png}: stone torches on the floor and a wall, a stone ladder, a curved
 * wooden rail and punji sticks on the floor (a joined 2x2 patch), on a wall and on the ceiling.
 * Then the Gadgets creative tab, {@code small_gadgets_creative_tab.png}.
 * {@code -PharnessSmallGadgetsOnly} runs these after the creative tab captures and exits.
 */
final class SmallGadgetHarnessCaptures {

    private record Angle(String name, int dx, int dy, int dz) {}

    private static final List<Angle> ANGLES = List.of(
            new Angle("front", 0, 2, -6), new Angle("corner", 5, 3, -4), new Angle("close", 1, 1, -3));
    private static final int SETTLE_TICKS = 30;

    private static int index;
    private static int ticks;
    private static BlockPos centre;

    /** @return whether every angle and the creative tab are taken */
    static boolean tick(Minecraft mc, BlockPos origin, BiConsumer<String, Object[]> failCheck) {
        if (index == ANGLES.size()) {
            return creativeTab(mc);
        }
        ScreenshotHarness.setHudHidden(mc, true);
        Angle angle = ANGLES.get(index);
        if (ticks++ == 0) {
            if (index == 0) {
                centre = origin.offset(0, 0, 8);
                build(mc, centre);
            }
            aim(mc, centre, angle);
        }
        if (ticks < SETTLE_TICKS) {
            return false;
        }
        if (mc.level != null && !mc.level.getBlockState(centre).is(ForgeweaveBlocks.PUNJI_STICKS.get())) {
            failCheck.accept("small gadget scene check FAILED: client sees {} at {}",
                    new Object[] {mc.level.getBlockState(centre), centre});
        }
        ScreenshotHarness.capture(mc, "small_gadgets_" + angle.name());
        ticks = 0;
        index++;
        return false;
    }

    /** The Gadgets tab of the creative inventory, {@code small_gadgets_creative_tab.png}. */
    private static boolean creativeTab(Minecraft mc) {
        if (ticks++ == 0) {
            ScreenshotHarness.setHudHidden(mc, false);
            HarnessChecks.showCreativeTab(mc, HarnessChecks.forgeweaveTabs().indexOf(ForgeweaveCreativeTab.GADGETS.get()));
            return false;
        }
        if (ticks < SETTLE_TICKS) {
            return false;
        }
        ScreenshotHarness.capture(mc, "small_gadgets_creative_tab");
        mc.gui.screen().onClose();
        return true;
    }

    private static void build(Minecraft mc, BlockPos centre) {
        var server = mc.getSingleplayerServer();
        server.execute(() -> {
            ServerLevel level = server.getPlayerList().getPlayers().get(0).level();
            // A back wall two blocks high along x, behind the scene (+z), with a roof slab over the
            // ceiling punji.
            for (int x = -4; x <= 4; x++) {
                for (int y = 0; y <= 2; y++) {
                    level.setBlockAndUpdate(centre.offset(x, y, 2), Blocks.STONE_BRICKS.defaultBlockState());
                }
            }
            level.setBlockAndUpdate(centre.offset(3, 2, 1), Blocks.STONE_BRICKS.defaultBlockState());

            Block punji = ForgeweaveBlocks.PUNJI_STICKS.get();
            for (BlockPos pos : List.of(centre, centre.east(), centre.south(), centre.south().east())) {
                place(level, pos, punji.defaultBlockState());
            }
            place(level, centre.offset(-1, 1, 1), punji.defaultBlockState().setValue(PunjiBlock.FACING, Direction.SOUTH));
            place(level, centre.offset(3, 1, 1), punji.defaultBlockState().setValue(PunjiBlock.FACING, Direction.UP));

            place(level, centre.offset(-3, 0, 0), ForgeweaveBlocks.STONE_TORCH.get().defaultBlockState());
            place(level, centre.offset(-2, 1, 1), ForgeweaveBlocks.STONE_WALL_TORCH.get().defaultBlockState()
                    .setValue(WallTorchBlock.FACING, Direction.NORTH));
            for (int y = 0; y <= 1; y++) {
                place(level, centre.offset(-4, y, 1), ForgeweaveBlocks.STONE_LADDER.get().defaultBlockState()
                        .setValue(LadderBlock.FACING, Direction.NORTH));
            }
            // An L of rail: a straight run along x that turns towards the camera.
            Block rail = ForgeweaveBlocks.WOODEN_RAIL.get();
            for (BlockPos pos : List.of(centre.offset(4, 0, 0), centre.offset(3, 0, 0), centre.offset(2, 0, 0),
                    centre.offset(2, 0, -1), centre.offset(2, 0, -2))) {
                place(level, pos, rail.defaultBlockState());
            }
        });
    }

    private static void place(ServerLevel level, BlockPos pos, BlockState state) {
        level.setBlockAndUpdate(pos, state);
        BlockState placed = level.getBlockState(pos);
        level.setBlockAndUpdate(pos, Block.updateFromNeighbourShapes(placed, level, pos));
    }

    private static void aim(Minecraft mc, BlockPos centre, Angle angle) {
        var server = mc.getSingleplayerServer();
        server.execute(() -> {
            ServerPlayer player = server.getPlayerList().getPlayers().get(0);
            BlockPos camera = centre.offset(angle.dx(), angle.dy(), angle.dz());
            player.teleportTo(camera.getX() + 0.5, camera.getY(), camera.getZ() + 0.5);
            player.lookAt(EntityAnchorArgument.Anchor.EYES, new Vec3(centre.getX() + 0.5, centre.getY() + 0.3, centre.getZ() + 1.0));
        });
    }

    private SmallGadgetHarnessCaptures() {}
}
