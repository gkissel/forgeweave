package dev.gkissel.forgeweave.client;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.stream.Stream;

import net.minecraft.client.Minecraft;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.Vec3;

import net.neoforged.fml.ModList;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

import dev.gkissel.forgeweave.block.ForgeweaveBlocks;
import dev.gkissel.forgeweave.block.SearedLook;
import dev.gkissel.forgeweave.block.SearedTankBlockEntity;
import dev.gkissel.forgeweave.block.SearedTier;
import dev.gkissel.forgeweave.block.SmelteryCore;
import dev.gkissel.forgeweave.item.ForgeweaveCreativeTab;
import dev.gkissel.forgeweave.item.ForgeweaveItems;
import dev.gkissel.forgeweave.jei.JeiScreenshotHarness;

/**
 * {@link ScreenshotHarness}'s pictures of the looks a seared block can keep ({@link SearedLook}),
 * {@code -PharnessSearedLooksOnly}: a small building in each look with no smeltery near it, the four tiers
 * side by side, the End looks as buildings and as smelteries beside the End tier, every pattern in each
 * look that no core paints, the smeltery creative tab and the recipe in JEI.
 */
final class SearedLookHarnessCaptures {

    /** One picture: what to build, where to stand and look relative to the scene, and how long to wait. */
    private record Shot(String fileName, Consumer<ServerLevel> build, Vec3 eye, Vec3 target, int settle) {}

    /** A screen to capture after the pictures, and what opens it. */
    private record Page(String fileName, Consumer<Minecraft> open) {}

    private static final List<SearedLook> TIERS = List.of(SearedLook.KEPT_STANDARD, SearedLook.KEPT_NETHER,
            SearedLook.KEPT_END, SearedLook.KEPT_DEEP);
    private static final List<SearedLook> END_LOOKS = List.of(SearedLook.KEPT_END, SearedLook.PALE_END,
            SearedLook.DRAGONBONE, SearedLook.DRAGONSCALE);

    /** The building's front from the ground up: `.` is the doorway. Each side wall repeats {@link #SIDE}. */
    private static final List<String> FRONT = List.of("PLB.BLP", "PGB.BGP", "PBFCFBP", "MRRKRRM");
    private static final List<String> SIDE = List.of("LLL", "BGB", "BBB", "RRR");
    private static final int WIDTH = 7;
    private static final int DEPTH = 5;
    /** From one building or smeltery to the next. */
    private static final int STEP = 9;

    private static List<Shot> shots;
    private static List<Page> pages;
    private static int index;
    private static int ticks;

    /** @return whether every picture is taken */
    static boolean tick(Minecraft mc, BlockPos origin, BiConsumer<String, Object[]> failCheck) {
        if (shots == null) {
            shots = shots(origin, failCheck);
            pages = pages(failCheck);
        }
        if (index < shots.size()) {
            Shot shot = shots.get(index);
            if (ticks++ == 0) {
                mc.options.hideGui = true;
                var server = mc.getSingleplayerServer();
                server.execute(() -> {
                    ServerPlayer player = server.getPlayerList().getPlayers().get(0);
                    clear(player.serverLevel(), origin);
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
        } else {
            Page page = pages.get(index - shots.size());
            if (ticks++ == 0) {
                mc.options.hideGui = false;
                page.open().accept(mc);
            }
            mc.getToasts().clear();
            if (ticks < DecorativeSearedHarnessCaptures.SETTLE_TICKS) {
                return false;
            }
            ScreenshotHarness.capture(mc, page.fileName());
            mc.screen.onClose();
        }
        ticks = 0;
        return ++index == shots.size() + pages.size();
    }

    private static List<Shot> shots(BlockPos origin, BiConsumer<String, Object[]> failCheck) {
        List<Shot> list = new ArrayList<>();
        int settle = DecorativeSearedHarnessCaptures.SETTLE_TICKS;
        for (SearedLook look : SearedLook.KEPT) {
            list.add(new Shot("seared_look_build_" + look.art(), level -> {
                building(level, origin.offset(-3, 0, 8), look);
                lamp(level, origin.offset(-5, 0, 7), look);
                lamp(level, origin.offset(5, 0, 7), look);
            }, new Vec3(-3.4, 4.4, 2.4), new Vec3(0.2, 2.2, 9.0), settle));
        }
        list.add(new Shot("seared_look_tiers_side_by_side", level -> row(level, origin, TIERS),
                new Vec3(0.5, 6.5, -4.6), new Vec3(0.5, 2.6, 8), settle));
        list.add(new Shot("seared_look_end_side_by_side", level -> row(level, origin, END_LOOKS),
                new Vec3(0.5, 6.5, -4.6), new Vec3(0.5, 2.6, 8), settle));
        for (SearedLook look : END_LOOKS) {
            list.add(new Shot("seared_look_patterns_" + look.art(), level -> patterns(level, origin.offset(-7, 0, 14), look),
                    new Vec3(0.5, 7.5, 2.4), new Vec3(0.5, 7.5, 14), settle));
            list.add(new Shot("seared_look_smeltery_" + look.art(), level -> DecorativeSearedHarnessCaptures.smeltery(level,
                    origin.offset(-3, 0, 8), SmelteryCore.END, state -> keep(state, look), failCheck),
                    new Vec3(-4.4, 6.6, 3.4), new Vec3(0.0, 2.2, 9.6), DecorativeSearedHarnessCaptures.SMELTERY_TICKS));
        }
        list.add(new Shot("seared_look_smelteries_side_by_side", level -> {
            for (int i = 0; i < END_LOOKS.size(); i++) {
                SearedLook look = END_LOOKS.get(i);
                DecorativeSearedHarnessCaptures.smeltery(level, column(origin, i).offset(0, 0, 8), SmelteryCore.END,
                        state -> keep(state, look), failCheck);
            }
        }, new Vec3(0.5, 6.5, -4.6), new Vec3(0.5, 2.6, 8), DecorativeSearedHarnessCaptures.SMELTERY_TICKS));
        return list;
    }

    private static List<Page> pages(BiConsumer<String, Object[]> failCheck) {
        List<Page> list = new ArrayList<>();
        list.add(new Page("seared_look_creative_tab", mc -> {
            HarnessChecks.showCreativeTab(mc, HarnessChecks.forgeweaveTabs().indexOf(ForgeweaveCreativeTab.SMELTERY.get()));
            // The Nether look, last in the third row, for its name and tooltip.
            PlannerHarnessCaptures.point(mc, 303, 129, problem -> failCheck.accept(problem, new Object[0]));
        }));
        if (ModList.get().isLoaded("jei")) {
            list.add(new Page("seared_look_jei", mc -> {
                PlannerHarnessCaptures.point(mc, 0, 0, problem -> failCheck.accept(problem, new Object[0]));
                if (!JeiScreenshotHarness.openRecipes(Stream.of(SearedLook.KEPT_NETHER, SearedLook.DRAGONSCALE)
                        .map(look -> look.on(new ItemStack(ForgeweaveItems.SEARED_BRICKS.get()))).toList())) {
                    failCheck.accept("seared look scene FAILED: JEI is not up", new Object[0]);
                }
            }));
        }
        return list;
    }

    private static void clear(ServerLevel level, BlockPos origin) {
        for (BlockPos pos : BlockPos.betweenClosed(origin.offset(-19, 0, 3), origin.offset(19, 16, 18))) {
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
        }
        // Grass turns to dirt under a building, which would show in the next picture.
        for (BlockPos pos : BlockPos.betweenClosed(origin.offset(-19, -1, 3), origin.offset(19, -1, 18))) {
            level.setBlock(pos, Blocks.GRASS_BLOCK.defaultBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    /** The near left corner of column {@code i} of four. The camera looks south, so its left is east. */
    private static BlockPos column(BlockPos origin, int i) {
        return origin.offset(STEP * (3 - i) - 2 * STEP + 1, 0, 0);
    }

    private static void row(ServerLevel level, BlockPos origin, List<SearedLook> looks) {
        for (int i = 0; i < looks.size(); i++) {
            building(level, column(origin, i).offset(0, 0, 8), looks.get(i));
        }
    }

    /** A small gatehouse with its front to the north: patterned walls, glass, a trimmed edge and a scaled roof. */
    private static void building(ServerLevel level, BlockPos corner, SearedLook look) {
        for (int y = 0; y < FRONT.size(); y++) {
            for (int x = 0; x < WIDTH; x++) {
                char letter = FRONT.get(y).charAt(x);
                if (letter != '.') {
                    set(level, corner.offset(x, y, 0), block(letter), look);
                }
                set(level, corner.offset(x, y, DEPTH - 1), block(letter == '.' ? 'B' : letter), look);
            }
            for (int z = 0; z < DEPTH - 2; z++) {
                Block block = block(SIDE.get(y).charAt(z));
                set(level, corner.offset(0, y, 1 + z), block, look);
                set(level, corner.offset(WIDTH - 1, y, 1 + z), block, look);
            }
        }
        int top = FRONT.size();
        for (int x = 0; x < WIDTH; x++) {
            for (int z = 0; z < DEPTH; z++) {
                boolean edge = x == 0 || z == 0 || x == WIDTH - 1 || z == DEPTH - 1;
                set(level, corner.offset(x, top, z), (edge ? ForgeweaveBlocks.SEARED_ROPE_TRIM : ForgeweaveBlocks.SEARED_TILE).get(), look);
                if (!edge) {
                    set(level, corner.offset(x, top + 1, z), ForgeweaveBlocks.SEARED_SCALES.get(), look);
                    set(level, corner.offset(x, 0, z), ForgeweaveBlocks.SEARED_PAVER.get(), look);
                }
            }
        }
    }

    private static Block block(char letter) {
        return switch (letter) {
            case 'P' -> ForgeweaveBlocks.SEARED_PILLAR.get();
            case 'L' -> ForgeweaveBlocks.SEARED_COBBLESTONE.get();
            case 'B' -> ForgeweaveBlocks.SEARED_BRICKS.get();
            case 'G' -> ForgeweaveBlocks.SEARED_GLASS.get();
            case 'F' -> ForgeweaveBlocks.SEARED_FANCY_BRICKS.get();
            case 'C' -> ForgeweaveBlocks.SEARED_CHISELED_STONE.get();
            case 'M' -> ForgeweaveBlocks.SEARED_FRAME.get();
            case 'R' -> ForgeweaveBlocks.SEARED_RUNES.get();
            case 'K' -> ForgeweaveBlocks.SEARED_CREEPER.get();
            default -> throw new IllegalArgumentException("no block for " + letter);
        };
    }

    /** A post with a tank of lava on it. */
    private static void lamp(ServerLevel level, BlockPos pos, SearedLook look) {
        set(level, pos, ForgeweaveBlocks.SEARED_STONE.get(), look);
        set(level, pos.above(), ForgeweaveBlocks.SEARED_PILLAR.get(), look);
        set(level, pos.above(2), ForgeweaveBlocks.SEARED_TANK.get(), look);
        if (level.getBlockEntity(pos.above(2)) instanceof SearedTankBlockEntity tank) {
            tank.tank().fill(new FluidStack(Fluids.LAVA, SearedTankBlockEntity.CAPACITY), IFluidHandler.FluidAction.EXECUTE);
        }
    }

    /** A 3x3 patch of each of the 25 flat patterns: the twelve from the smeltery first, then the thirteen after them. */
    private static void patterns(ServerLevel level, BlockPos corner, SearedLook look) {
        List<Block> blocks = new ArrayList<>(List.of(ForgeweaveBlocks.SEARED_BRICKS.get(), ForgeweaveBlocks.SEARED_STONE.get(),
                ForgeweaveBlocks.SEARED_COBBLESTONE.get(), ForgeweaveBlocks.SEARED_PAVER.get(),
                ForgeweaveBlocks.SEARED_CRACKED_BRICKS.get(), ForgeweaveBlocks.SEARED_FANCY_BRICKS.get(),
                ForgeweaveBlocks.SEARED_SQUARE_BRICKS.get(), ForgeweaveBlocks.SEARED_TRIANGLE_BRICKS.get(),
                ForgeweaveBlocks.SEARED_SMALL_BRICKS.get(), ForgeweaveBlocks.SEARED_ROAD.get(),
                ForgeweaveBlocks.SEARED_TILE.get(), ForgeweaveBlocks.SEARED_CREEPER.get()));
        ForgeweaveBlocks.DECORATIVE_SEARED.forEach(block -> blocks.add(block.get()));
        for (int i = 0; i < blocks.size(); i++) {
            BlockPos patch = corner.offset(3 * (4 - i % 5), 3 * (4 - i / 5), 0);
            for (BlockPos pos : BlockPos.betweenClosed(patch, patch.offset(2, 2, 0))) {
                set(level, pos, blocks.get(i), look);
            }
        }
    }

    private static void set(ServerLevel level, BlockPos pos, Block block, SearedLook look) {
        level.setBlockAndUpdate(pos, keep(block.defaultBlockState(), look));
    }

    private static BlockState keep(BlockState state, SearedLook look) {
        return state.trySetValue(SearedTier.LOOK, look);
    }

    private SearedLookHarnessCaptures() {}
}
