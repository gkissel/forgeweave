package dev.gkissel.forgeweave.client;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

import net.minecraft.client.Minecraft;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.BlockItemStateProperties;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.Vec3;

import net.neoforged.fml.ModList;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

import dev.gkissel.forgeweave.block.ForgeweaveBlocks;
import dev.gkissel.forgeweave.block.SearedLook;
import dev.gkissel.forgeweave.block.SearedTankBlockEntity;
import dev.gkissel.forgeweave.item.ForgeweaveCreativeTab;
import dev.gkissel.forgeweave.item.ForgeweaveItems;
import dev.gkissel.forgeweave.jei.JeiScreenshotHarness;

/**
 * {@link ScreenshotHarness}'s pictures of the looks a seared block can keep ({@link SearedLook}),
 * {@code -PharnessSearedLooksOnly}: a small house in each look with no smeltery near it, roof, steps and
 * trim made of stairs and slabs, then all the houses side by side, every seared stairs and slab in every
 * look on one wall, the smeltery creative tab, and in JEI the recipes and what a search for them lists.
 */
final class SearedLookHarnessCaptures {

    /** One picture: what to build, and where to stand and look relative to the scene. */
    private record Shot(String fileName, Consumer<ServerLevel> build, Vec3 eye, Vec3 target) {}

    /** A screen to capture after the pictures, and what opens it. */
    private record Page(String fileName, Consumer<Minecraft> open) {}

    /** The front between ground floor and eaves, from the plinth up: `.` is the doorway, `<->` its arch. */
    private static final List<String> FRONT = List.of("LLLLLLL", "PB...BP", "PG...GP", "PB<->BP");
    private static final List<String> SIDE = List.of("LLL", "BBB", "BGB", "RRR");
    private static final int WIDTH = 7;
    private static final int DEPTH = 5;
    private static final int SETTLE_TICKS = 40;
    /** From one house to the next. */
    private static final int STEP = 10;

    private static List<Shot> shots;
    private static List<Page> pages;
    private static int index;
    private static int ticks;

    /** @return whether every picture is taken */
    static boolean tick(Minecraft mc, BlockPos origin, BiConsumer<String, Object[]> failCheck) {
        if (shots == null) {
            shots = shots(origin);
            pages = pages(failCheck);
        }
        if (index < shots.size()) {
            Shot shot = shots.get(index);
            if (ticks++ == 0) {
                ScreenshotHarness.hideHud(mc, true);
                var server = mc.getSingleplayerServer();
                server.execute(() -> {
                    ServerPlayer player = server.getPlayerList().getPlayers().get(0);
                    clear(player.level(), origin);
                    shot.build().accept(player.level());
                    player.getAbilities().flying = true;
                    player.onUpdateAbilities();
                    Vec3 base = Vec3.atLowerCornerOf(origin);
                    Vec3 eye = base.add(shot.eye());
                    player.teleportTo(eye.x, eye.y - player.getEyeHeight(), eye.z);
                    player.lookAt(EntityAnchorArgument.Anchor.EYES, base.add(shot.target()));
                });
            }
            if (ticks < SETTLE_TICKS) {
                return false;
            }
            ScreenshotHarness.capture(mc, shot.fileName());
        } else {
            Page page = pages.get(index - shots.size());
            if (ticks++ == 0) {
                ScreenshotHarness.hideHud(mc, false);
                page.open().accept(mc);
            }
            mc.gui.toastManager().clear();
            if (ticks < SETTLE_TICKS) {
                return false;
            }
            ScreenshotHarness.capture(mc, page.fileName());
            mc.gui.screen().onClose();
        }
        ticks = 0;
        return ++index == shots.size() + pages.size();
    }

    private static List<Shot> shots(BlockPos origin) {
        List<Shot> list = new ArrayList<>();
        for (SearedLook look : SearedLook.KEPT) {
            list.add(new Shot("seared_look_build_" + look.art(), level -> {
                house(level, origin.offset(-3, 0, 9), look);
                lamp(level, origin.offset(-5, 0, 7), look);
                lamp(level, origin.offset(5, 0, 7), look);
            }, new Vec3(-4.6, 5.2, 2.0), new Vec3(-0.2, 3.3, 10.0)));
        }
        list.add(new Shot("seared_look_side_by_side", level -> {
            for (int i = 0; i < SearedLook.KEPT.size(); i++) {
                // The camera looks south, so its left is east.
                house(level, origin.offset(STEP * (3 - i) - 2 * STEP + 2, 0, 9), SearedLook.KEPT.get(i));
            }
        }, new Vec3(0.5, 7.0, -6.4), new Vec3(0.5, 3.4, 9)));
        list.add(new Shot("seared_look_stairs_and_slabs", level -> trimWall(level, origin.offset(-6, 0, 12)),
                new Vec3(0.5, 6.4, 3.0), new Vec3(0.5, 5.4, 12)));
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
            list.add(jei("seared_look_jei", failCheck, () -> JeiScreenshotHarness.openRecipes(List.of(
                    SearedLook.KEPT_NETHER.on(new ItemStack(ForgeweaveItems.SEARED_BRICKS.get())),
                    SearedLook.KEPT_DEEP.on(new ItemStack(ForgeweaveItems.SEARED_BRICKS.get()))))));
            list.add(jei("seared_look_jei_grout", failCheck, () -> JeiScreenshotHarness.openUses(
                    SearedLook.KEPT_NETHER.on(new ItemStack(ForgeweaveItems.SEARED_BRICKS.get())))));
            list.add(jei("seared_look_jei_stairs", failCheck, () -> JeiScreenshotHarness.openRecipes(List.of(
                    SearedLook.KEPT_NETHER.on(new ItemStack(ForgeweaveItems.SEARED_STAIRS_BRICKS.get()))))));
            list.add(jei("seared_look_jei_list", failCheck, () -> JeiScreenshotHarness.search("seared brick")
                    && JeiScreenshotHarness.openRecipes(List.of(new ItemStack(ForgeweaveItems.SEARED_STAIRS_BRICKS.get())))));
        }
        return list;
    }

    private static Page jei(String fileName, BiConsumer<String, Object[]> failCheck, BooleanSupplier open) {
        return new Page(fileName, mc -> {
            PlannerHarnessCaptures.point(mc, 0, 0, problem -> failCheck.accept(problem, new Object[0]));
            if (!open.getAsBoolean()) {
                failCheck.accept("seared look scene FAILED: JEI is not up for {}", new Object[] {fileName});
            }
        });
    }

    private static void clear(ServerLevel level, BlockPos origin) {
        for (BlockPos pos : BlockPos.betweenClosed(origin.offset(-22, 0, 3), origin.offset(22, 16, 18))) {
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
        }
        // Grass turns to dirt under a building, which would show in the next picture.
        for (BlockPos pos : BlockPos.betweenClosed(origin.offset(-22, -1, 3), origin.offset(22, -1, 18))) {
            level.setBlock(pos, Blocks.GRASS_BLOCK.defaultBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    /** A small house with its front to the north, on a plinth with steps up to an arched door and a gable roof. */
    private static void house(ServerLevel level, BlockPos corner, SearedLook look) {
        for (int y = 0; y < FRONT.size(); y++) {
            for (int x = 0; x < WIDTH; x++) {
                letter(level, corner.offset(x, y, 0), FRONT.get(y).charAt(x), look);
                letter(level, corner.offset(x, y, DEPTH - 1), y > 0 && x > 1 && x < 5 ? 'B' : FRONT.get(y).charAt(x), look);
            }
            for (int z = 0; z < DEPTH - 2; z++) {
                letter(level, corner.offset(0, y, 1 + z), SIDE.get(y).charAt(z), look);
                letter(level, corner.offset(WIDTH - 1, y, 1 + z), SIDE.get(y).charAt(z), look);
            }
        }
        for (int x = 1; x < WIDTH - 1; x++) {
            for (int z = 1; z < DEPTH - 1; z++) {
                set(level, corner.offset(x, 0, z), ForgeweaveBlocks.SEARED_PAVER.get(), look);
            }
            boolean steps = x > 1 && x < WIDTH - 2;
            set(level, corner.offset(x, 0, -1), steps ? stairs(ForgeweaveBlocks.SEARED_STAIRS_COBBLESTONE.get(), Direction.SOUTH, Half.BOTTOM)
                    : slab(ForgeweaveBlocks.SEARED_SLAB_COBBLESTONE.get(), SlabType.BOTTOM), look);
            if (!steps) {
                set(level, corner.offset(x, 1, -1), stairs(ForgeweaveBlocks.SEARED_STAIRS_BRICKS.get(), Direction.SOUTH, Half.TOP), look);
            }
        }
        int eaves = FRONT.size();
        for (int x = -1; x <= WIDTH; x++) {
            for (int i = 0; i <= DEPTH / 2; i++) {
                set(level, corner.offset(x, eaves + i, i - 1), stairs(ForgeweaveBlocks.SEARED_STAIRS_TILE.get(), Direction.SOUTH, Half.BOTTOM), look);
                set(level, corner.offset(x, eaves + i, DEPTH - i), stairs(ForgeweaveBlocks.SEARED_STAIRS_TILE.get(), Direction.NORTH, Half.BOTTOM), look);
                for (int z = i; z < DEPTH - i; z++) {
                    if (x == 0 || x == WIDTH - 1) {
                        letter(level, corner.offset(x, eaves + i, z), i == 0 && z == DEPTH / 2 ? 'C' : 'B', look);
                    }
                }
            }
            set(level, corner.offset(x, eaves + DEPTH / 2 + 1, DEPTH / 2), slab(ForgeweaveBlocks.SEARED_SLAB_STONE.get(), SlabType.BOTTOM), look);
        }
    }

    private static void letter(ServerLevel level, BlockPos pos, char letter, SearedLook look) {
        BlockState state = switch (letter) {
            case '.' -> Blocks.AIR.defaultBlockState();
            case '<' -> stairs(ForgeweaveBlocks.SEARED_STAIRS_BRICKS.get(), Direction.WEST, Half.TOP);
            case '-' -> slab(ForgeweaveBlocks.SEARED_SLAB_BRICKS.get(), SlabType.TOP);
            case '>' -> stairs(ForgeweaveBlocks.SEARED_STAIRS_BRICKS.get(), Direction.EAST, Half.TOP);
            case 'P' -> ForgeweaveBlocks.SEARED_PILLAR.get().defaultBlockState();
            case 'L' -> ForgeweaveBlocks.SEARED_COBBLESTONE.get().defaultBlockState();
            case 'B' -> ForgeweaveBlocks.SEARED_BRICKS.get().defaultBlockState();
            case 'G' -> ForgeweaveBlocks.SEARED_GLASS.get().defaultBlockState();
            case 'C' -> ForgeweaveBlocks.SEARED_CHISELED_STONE.get().defaultBlockState();
            case 'R' -> ForgeweaveBlocks.SEARED_RUNES.get().defaultBlockState();
            default -> throw new IllegalArgumentException("no block for " + letter);
        };
        set(level, pos, state, look);
    }

    private static BlockState stairs(Block block, Direction up, Half half) {
        return block.defaultBlockState().setValue(StairBlock.FACING, up).setValue(StairBlock.HALF, half);
    }

    private static BlockState slab(Block block, SlabType type) {
        return block.defaultBlockState().setValue(SlabBlock.TYPE, type);
    }

    /** A post with a tank of lava on it under a slab. */
    private static void lamp(ServerLevel level, BlockPos pos, SearedLook look) {
        set(level, pos, ForgeweaveBlocks.SEARED_STONE.get(), look);
        set(level, pos.above(), ForgeweaveBlocks.SEARED_TANK.get(), look);
        set(level, pos.above(2), ForgeweaveBlocks.SEARED_SLAB_STONE.get(), look);
        if (level.getBlockEntity(pos.above()) instanceof SearedTankBlockEntity tank) {
            tank.tank().fill(new FluidStack(Fluids.LAVA, SearedTankBlockEntity.CAPACITY), IFluidHandler.FluidAction.EXECUTE);
        }
    }

    /** Two rows per look from the top, the twelve stairs and below them the twelve slabs, then a gap. One pattern per column. */
    private static void trimWall(ServerLevel level, BlockPos corner) {
        List<Block> trim = ForgeweaveItems.ITEMS.getEntries().stream().map(item -> new ItemStack(item.get()))
                .filter(SearedLook::isTrim).map(stack -> ((BlockItem) stack.getItem()).getBlock()).toList();
        List<Block> stairs = trim.stream().filter(StairBlock.class::isInstance).toList();
        List<Block> slabs = trim.stream().filter(SlabBlock.class::isInstance).toList();
        for (int i = 0; i < SearedLook.KEPT.size(); i++) {
            int y = 3 * (SearedLook.KEPT.size() - 1 - i);
            for (int x = 0; x < stairs.size(); x++) {
                BlockPos at = corner.offset(stairs.size() - 1 - x, y, 0);
                set(level, at.above(), stairs(stairs.get(x), Direction.SOUTH, Half.BOTTOM), SearedLook.KEPT.get(i));
                set(level, at, slab(slabs.get(x), SlabType.BOTTOM), SearedLook.KEPT.get(i));
            }
        }
    }

    private static void set(ServerLevel level, BlockPos pos, Block block, SearedLook look) {
        set(level, pos, block.defaultBlockState(), look);
    }

    /** Through the item, as a player's block gets its look, which on stairs and slabs may be the plain one. */
    private static void set(ServerLevel level, BlockPos pos, BlockState state, SearedLook look) {
        BlockItemStateProperties kept = look.on(new ItemStack(state.getBlock())).getOrDefault(DataComponents.BLOCK_STATE,
                BlockItemStateProperties.EMPTY);
        level.setBlockAndUpdate(pos, kept.apply(state));
    }

    private SearedLookHarnessCaptures() {}
}
