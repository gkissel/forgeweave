package dev.gkissel.forgeweave.client;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.UnaryOperator;

import net.minecraft.client.Minecraft;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.Vec3;

import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

import dev.gkissel.forgeweave.block.FaucetBlock;
import dev.gkissel.forgeweave.block.FaucetBlockEntity;
import dev.gkissel.forgeweave.block.ForgeweaveBlocks;
import dev.gkissel.forgeweave.block.SearedTankBlockEntity;
import dev.gkissel.forgeweave.block.SearedTier;
import dev.gkissel.forgeweave.block.SmelteryControllerBlockEntity;
import dev.gkissel.forgeweave.block.SmelteryCore;
import dev.gkissel.forgeweave.item.ForgeweaveCreativeTab;

/**
 * {@link ScreenshotHarness}'s pictures of the decorative seared blocks (issue #1476),
 * {@code -PharnessDecorativeSearedOnly}. Per tier: a wall with a 3x3 patch of each of the thirteen beside
 * Seared Bricks and Seared Tiles, a working smeltery built out of all of them, and a wall of runes. Then
 * the pillar along its three axes and the smeltery creative tab.
 */
final class DecorativeSearedHarnessCaptures {

    /** One picture: what to build, where to stand and look relative to the scene, and how long to wait. */
    private record Shot(String fileName, Consumer<ServerLevel> build, Vec3 eye, Vec3 target, int settle) {}

    static final int SETTLE_TICKS = 40;
    /** Long enough for the tier wave (60 ticks) to repaint the shell and for the first ore to melt. */
    static final int SMELTERY_TICKS = 700;
    /** A faucet's 144 mB runs for 24 ticks, so this is the middle of a pour. */
    private static final int POUR_TICKS = 12;
    private static final int PATCH_COLUMNS = 5;

    /** Outer width and depth of the smeltery, and its courses from the bottom, seen from outside. */
    private static final int SIZE = 7;
    private static final List<List<Block>> FRONT = List.of(
            row(ForgeweaveBlocks.SEARED_BRACE.get(), ForgeweaveBlocks.SEARED_DUCT.get(), ForgeweaveBlocks.SEARED_LONG_BRICKS.get(),
                    ForgeweaveBlocks.SEARED_DRAIN.get(), ForgeweaveBlocks.SEARED_BRACE.get()),
            row(ForgeweaveBlocks.SEARED_WEAVE.get(), ForgeweaveBlocks.SEARED_GAUGE.get(), ForgeweaveBlocks.STANDARD_CORE.get(),
                    ForgeweaveBlocks.SEARED_TANK.get(), ForgeweaveBlocks.SEARED_WEAVE.get()),
            row(ForgeweaveBlocks.SEARED_RUNES.get(), ForgeweaveBlocks.SEARED_HONEYCOMB.get(), ForgeweaveBlocks.SEARED_RUNES.get(),
                    ForgeweaveBlocks.SEARED_HONEYCOMB.get(), ForgeweaveBlocks.SEARED_RUNES.get()));
    private static final List<List<Block>> SIDE = List.of(
            row(ForgeweaveBlocks.SEARED_SMOOTH_COURSES.get(), ForgeweaveBlocks.SEARED_SMOOTH_COURSES.get(),
                    ForgeweaveBlocks.SEARED_CHUTE.get(), ForgeweaveBlocks.SEARED_SMOOTH_COURSES.get(),
                    ForgeweaveBlocks.SEARED_SMOOTH_COURSES.get()),
            row(ForgeweaveBlocks.SEARED_HERRINGBONE.get(), ForgeweaveBlocks.SEARED_GLASS.get(), ForgeweaveBlocks.SEARED_WINDOW.get(),
                    ForgeweaveBlocks.SEARED_GLASS.get(), ForgeweaveBlocks.SEARED_HERRINGBONE.get()),
            row(ForgeweaveBlocks.SEARED_SCALES.get(), ForgeweaveBlocks.SEARED_SCALES.get(), ForgeweaveBlocks.SEARED_SCALES.get(),
                    ForgeweaveBlocks.SEARED_SCALES.get(), ForgeweaveBlocks.SEARED_SCALES.get()));

    private static List<Shot> shots;
    private static int index;
    private static int ticks;

    private static List<Block> row(Block... blocks) {
        return List.of(blocks);
    }

    /** @return whether every shot is taken */
    static boolean tick(Minecraft mc, BlockPos origin, BiConsumer<String, Object[]> failCheck) {
        if (shots == null) {
            shots = shots(origin, failCheck);
        }
        if (index < shots.size()) {
            Shot shot = shots.get(index);
            if (ticks++ == 0) {
                mc.options.hideGui = true;
                var server = mc.getSingleplayerServer();
                server.execute(() -> {
                    ServerPlayer player = server.getPlayerList().getPlayers().get(0);
                    shot.build().accept(player.serverLevel());
                    player.getAbilities().flying = true;
                    player.onUpdateAbilities();
                    Vec3 base = Vec3.atLowerCornerOf(origin);
                    Vec3 eye = base.add(shot.eye());
                    player.teleportTo(eye.x, eye.y - player.getEyeHeight(), eye.z);
                    player.lookAt(EntityAnchorArgument.Anchor.EYES, base.add(shot.target()));
                });
            }
            if (ticks < shot.settle()) {
                return false;
            }
            ScreenshotHarness.capture(mc, shot.fileName());
            ticks = 0;
            index++;
            return false;
        }
        if (ticks++ == 0) {
            mc.options.hideGui = false;
            HarnessChecks.showCreativeTab(mc, HarnessChecks.forgeweaveTabs().indexOf(ForgeweaveCreativeTab.SMELTERY.get()));
            return false;
        }
        if (ticks < SETTLE_TICKS) {
            return false;
        }
        ScreenshotHarness.capture(mc, "decorative_seared_creative_tab");
        mc.screen.onClose();
        return true;
    }

    private static List<Shot> shots(BlockPos origin, BiConsumer<String, Object[]> failCheck) {
        List<Shot> list = new ArrayList<>();
        for (SmelteryCore tier : SmelteryCore.values()) {
            list.add(new Shot("decorative_seared_wall_" + tier.getSerializedName(), level -> {
                clear(level, origin);
                wall(level, origin.offset(-7, 0, 12), tier);
            }, new Vec3(0.5, 4.5, 4.4), new Vec3(0.5, 4.5, 12), SETTLE_TICKS));
        }
        for (SmelteryCore tier : SmelteryCore.values()) {
            String name = "decorative_seared_smeltery_" + tier.getSerializedName();
            BlockPos corner = origin.offset(-3, 0, 8);
            list.add(new Shot(name, level -> {
                clear(level, origin);
                smeltery(level, corner, tier, state -> state, failCheck);
            }, new Vec3(-5.6, 7.4, 2.2), new Vec3(0.2, 1.8, 10.2), SMELTERY_TICKS));
            list.add(new Shot(name + "_pouring", level -> {
                if (!(level.getBlockEntity(corner.offset(2, 1, -1)) instanceof FaucetBlockEntity faucet) || !faucet.activate()) {
                    failCheck.accept("decorative seared scene FAILED: the {} smeltery has nothing to pour", new Object[] {tier});
                }
            }, new Vec3(0.5, 2.6, 3.0), new Vec3(0.5, 2.2, 8), POUR_TICKS));
        }
        list.add(new Shot("decorative_seared_pillars", level -> {
            clear(level, origin);
            pillars(level, origin.offset(-7, 0, 10));
        }, new Vec3(-3.0, 5.2, 3.6), new Vec3(0.8, 0.8, 10.5), SETTLE_TICKS));
        for (SmelteryCore tier : SmelteryCore.values()) {
            list.add(new Shot("decorative_seared_runes_" + tier.getSerializedName(), level -> {
                clear(level, origin);
                for (BlockPos pos : BlockPos.betweenClosed(origin.offset(-5, 0, 9), origin.offset(5, 5, 9))) {
                    set(level, pos, ForgeweaveBlocks.SEARED_RUNES.get(), tier);
                }
            }, new Vec3(0.5, 3.0, 4.9), new Vec3(0.5, 3.0, 9), SETTLE_TICKS));
        }
        return list;
    }

    private static void clear(ServerLevel level, BlockPos origin) {
        for (BlockPos pos : BlockPos.betweenClosed(origin.offset(-9, 0, 3), origin.offset(9, 11, 18))) {
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    /** Fifteen 3x3 patches from the top left: the thirteen in creative-tab order, then Seared Bricks and Seared Tiles. */
    private static void wall(ServerLevel level, BlockPos corner, SmelteryCore tier) {
        List<Block> blocks = new ArrayList<>();
        ForgeweaveBlocks.DECORATIVE_SEARED.forEach(block -> blocks.add(block.get()));
        blocks.add(ForgeweaveBlocks.SEARED_BRICKS.get());
        blocks.add(ForgeweaveBlocks.SEARED_TILE.get());
        for (int i = 0; i < blocks.size(); i++) {
            // The camera looks south, so its left is east.
            int x = 3 * (PATCH_COLUMNS - 1 - i % PATCH_COLUMNS);
            int y = 3 * (2 - i / PATCH_COLUMNS);
            for (BlockPos pos : BlockPos.betweenClosed(corner.offset(x, y, 0), corner.offset(x + 2, y + 2, 0))) {
                set(level, pos, blocks.get(i), tier);
            }
        }
    }

    /** Four stacks, one per tier, each beside a pillar lying east to west and one lying north to south. */
    private static void pillars(ServerLevel level, BlockPos corner) {
        BlockState pillar = ForgeweaveBlocks.SEARED_PILLAR.get().defaultBlockState();
        for (SmelteryCore tier : SmelteryCore.values()) {
            BlockPos at = corner.offset(4 * (3 - tier.ordinal()), 0, 0);
            BlockState tiered = SearedTier.withTier(pillar, tier);
            for (int i = 0; i < 3; i++) {
                level.setBlockAndUpdate(at.offset(0, i, 2), tiered);
                level.setBlockAndUpdate(at.offset(i, 0, 0), tiered.setValue(RotatedPillarBlock.AXIS, Direction.Axis.X));
                level.setBlockAndUpdate(at.offset(2, 0, 2 + i), tiered.setValue(RotatedPillarBlock.AXIS, Direction.Axis.Z));
            }
        }
    }

    /**
     * A 5x5 smeltery whose shell is all thirteen blocks and its working parts, placed at the standard
     * tier so that the core has to repaint it, unless {@code look} gives the blocks a look to keep. It
     * gets lava, raw metal, and a faucet over a basin.
     */
    static void smeltery(ServerLevel level, BlockPos corner, SmelteryCore tier, UnaryOperator<BlockState> look,
            BiConsumer<String, Object[]> failCheck) {
        int last = SIZE - 1;
        BlockPos corePos = null;
        for (int x = 0; x < SIZE; x++) {
            for (int z = 0; z < SIZE; z++) {
                boolean edgeX = x == 0 || x == last;
                boolean edgeZ = z == 0 || z == last;
                level.setBlockAndUpdate(corner.offset(x, 0, z), look.apply((edgeX || edgeZ ? ForgeweaveBlocks.SEARED_FRAME
                        : ForgeweaveBlocks.SEARED_RIVETED_PLATE).get().defaultBlockState()));
                if (!edgeX && !edgeZ) {
                    continue;
                }
                for (int y = 1; y <= 4; y++) {
                    BlockPos pos = corner.offset(x, y, z);
                    if (edgeX && edgeZ) {
                        level.setBlockAndUpdate(pos, look.apply((y == 4 ? ForgeweaveBlocks.SEARED_CHISELED_STONE
                                : ForgeweaveBlocks.SEARED_PILLAR).get().defaultBlockState()));
                        continue;
                    }
                    if (y == 4) {
                        level.setBlockAndUpdate(pos, look.apply(ForgeweaveBlocks.SEARED_ROPE_TRIM.get().defaultBlockState()));
                        continue;
                    }
                    Direction out = z == 0 ? Direction.NORTH : z == last ? Direction.SOUTH : x == 0 ? Direction.WEST : Direction.EAST;
                    // The front reads from the camera's left, which is east.
                    Block block = z == 0 ? FRONT.get(y - 1).get(last - 1 - x)
                            : z == last ? ForgeweaveBlocks.SEARED_LONG_BRICKS.get() : SIDE.get(y - 1).get(z - 1);
                    if (block == ForgeweaveBlocks.STANDARD_CORE.get()) {
                        corePos = pos;
                        continue;
                    }
                    BlockState state = look.apply(block.defaultBlockState());
                    level.setBlockAndUpdate(pos, state.hasProperty(BlockStateProperties.HORIZONTAL_FACING)
                            ? state.setValue(BlockStateProperties.HORIZONTAL_FACING, out) : state);
                    if (level.getBlockEntity(pos) instanceof SearedTankBlockEntity tank) {
                        tank.tank().fill(new FluidStack(Fluids.LAVA, SearedTankBlockEntity.CAPACITY * 3 / 4),
                                IFluidHandler.FluidAction.EXECUTE);
                    }
                }
            }
        }
        // The drain is the fourth block of the front's bottom course from the left.
        BlockPos drain = corner.offset(last - 4, 1, 0);
        level.setBlockAndUpdate(drain.north().below(), ForgeweaveBlocks.CASTING_BASIN.get().defaultBlockState());
        level.setBlockAndUpdate(corePos, SmelteryTierScene.core(tier).defaultBlockState()
                .setValue(HorizontalDirectionalBlock.FACING, Direction.NORTH));
        level.setBlockAndUpdate(drain.north(), Block.updateFromNeighbourShapes(ForgeweaveBlocks.FAUCET.get().defaultBlockState()
                .setValue(FaucetBlock.FACING, Direction.SOUTH), level, drain.north()));
        if (!(level.getBlockEntity(corePos) instanceof SmelteryControllerBlockEntity core)) {
            failCheck.accept("decorative seared scene FAILED: no core at {}", new Object[] {corePos});
            return;
        }
        core.updateStructure();
        if (!core.isFormed()) {
            failCheck.accept("decorative seared scene FAILED: the {} smeltery did not form: {}",
                    new Object[] {tier, core.lastResult().getString()});
        }
        for (int i = 0; i < 6; i++) {
            core.insertForMelting(new ItemStack(i % 2 == 0 ? Items.RAW_COPPER : Items.RAW_GOLD));
        }
        for (int i = 0; i < 4; i++) {
            core.insertForMelting(new ItemStack(Items.IRON_BLOCK));
        }
    }

    private static void set(ServerLevel level, BlockPos pos, Block block, SmelteryCore tier) {
        level.setBlockAndUpdate(pos, SearedTier.withTier(block.defaultBlockState(), tier));
    }

    private DecorativeSearedHarnessCaptures() {}
}
