package dev.gkissel.forgeweave.client;

import java.util.List;
import java.util.function.BiConsumer;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FaceAttachedHorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;

import dev.gkissel.forgeweave.block.DryingRackBlockEntity;
import dev.gkissel.forgeweave.block.ForgeweaveBlocks;
import dev.gkissel.forgeweave.item.ForgeweaveDataComponents;
import dev.gkissel.forgeweave.item.ForgeweaveItems;
import dev.gkissel.forgeweave.item.MomsSpaghettiItem;

/**
 * {@link ScreenshotHarness}'s Drying Rack pictures, {@code -PharnessDryingRackOnly}: a floor, a wall
 * and a ceiling rack in a row, each made from a different slab and each with an item drying, seen
 * whole and then one at a time, and the inventory holding the ten jerkies, the four spaghetti
 * stages (Mom's Spaghetti plain, sauced and with meat) and three racks.
 */
final class DryingRackHarnessCaptures {

    private record Shot(String fileName, double x, double y, double z, float yaw, float pitch, boolean gui) {
        Shot(String fileName, double x, double y, double z, float yaw, float pitch) {
            this(fileName, x, y, z, yaw, pitch, false);
        }
    }

    private static final int SETTLE_TICKS = 40;
    private static final int SPACING = 3;
    /** The connected row: {@link #ROW_LENGTH} floor racks along x, filled by one click on the first. */
    private static final int ROW_Z = 8;
    private static final int ROW_LENGTH = 6;
    /** How far the row's third rack is dried ahead of the others, for a mid-way Jade percentage. */
    private static final int JADE_RACK = 2;
    private static final int JADE_TICKS = 2600;

    private static final List<Shot> SHOTS = List.of(
            new Shot("drying_rack_all", 3.5, 2.6, -3.2, 0.0F, 20.0F),
            new Shot("drying_rack_floor", 0.5, 1.6, -1.6, 0.0F, 30.0F),
            new Shot("drying_rack_wall", 3.5, 2.2, -1.6, 0.0F, 15.0F),
            new Shot("drying_rack_ceiling", 6.5, 1.4, -1.6, 0.0F, -10.0F),
            new Shot("drying_rack_connected", 3.0, 2.4, ROW_Z - 2.8, 0.0F, 28.0F),
            // gui on, aimed at the third rack of the row, so Jade draws its tooltip for it.
            new Shot("drying_rack_jade", 2.5, 1.6, ROW_Z - 1.6, 0.0F, 35.0F, true));

    private static int index;
    private static int ticks;

    /** @return whether every shot is taken */
    static boolean tick(Minecraft mc, BlockPos origin, BiConsumer<String, Object[]> failCheck) {
        BlockPos base = origin.offset(-3, 0, 4);
        if (index == 0 && ticks == 0) {
            stage(mc, base);
        }
        ticks++;
        hideHud(mc, true);
        if (index < SHOTS.size()) {
            Shot shot = SHOTS.get(index);
            ArmorStand camera = new ArmorStand(mc.level, base.getX() + shot.x(), base.getY() + shot.y() - 1.62,
                    base.getZ() + shot.z());
            camera.setInvisible(true);
            camera.snapTo(camera.getX(), camera.getY(), camera.getZ(), shot.yaw(), shot.pitch());
            camera.yHeadRot = shot.yaw();
            camera.yHeadRotO = shot.yaw();
            camera.setXRot(shot.pitch());
            camera.xRotO = shot.pitch();
            mc.setCameraEntity(camera);
            hideHud(mc, !shot.gui());
            mc.gui.toastManager().clear();
            if (ticks < SETTLE_TICKS) {
                return false;
            }
            if (index == 0) {
                check(mc, base, failCheck);
            }
            if (shot.fileName().equals("drying_rack_connected")) {
                checkRow(mc, base, failCheck);
            }
            ScreenshotHarness.capture(mc, shot.fileName());
            ticks = 0;
            index++;
            return false;
        }
        // The inventory shot: survival inventory, so the items sit in plain slots.
        if (ticks == 1) {
            mc.setCameraEntity(mc.player);
            hideHud(mc, false);
            mc.gui.setScreen(new InventoryScreen(mc.player));
        }
        if (ticks < SETTLE_TICKS) {
            return false;
        }
        ScreenshotHarness.capture(mc, "drying_rack_items");
        mc.gui.setScreen(null);
        return true;
    }

    /** 26.1 moved F1's flag off the options onto the HUD, which only toggles. */
    private static void hideHud(Minecraft mc, boolean hidden) {
        if (mc.gui.hud.isHidden() != hidden) {
            mc.gui.hud.toggle();
        }
    }

    private static void stage(Minecraft mc, BlockPos base) {
        var server = mc.getSingleplayerServer();
        server.execute(() -> {
            ServerPlayer player = server.getPlayerList().getPlayers().get(0);
            ServerLevel level = player.level();
            for (int dx = -1; dx <= 3 * SPACING; dx++) {
                for (int dy = 0; dy <= 4; dy++) {
                    for (int dz = -4; dz <= ROW_Z + 2; dz++) {
                        level.setBlockAndUpdate(base.offset(dx, dy, dz), Blocks.AIR.defaultBlockState());
                    }
                }
            }
            // Floor: on the ground. Wall: on the north face of a stone block. Ceiling: under a plank.
            BlockPos floor = base;
            BlockPos wallSupport = base.offset(SPACING, 1, 1);
            BlockPos wall = wallSupport.north();
            BlockPos ceilingSupport = base.offset(2 * SPACING, 2, 0);
            BlockPos ceiling = ceilingSupport.below();
            level.setBlockAndUpdate(wallSupport, Blocks.STONE_BRICKS.defaultBlockState());
            level.setBlockAndUpdate(ceilingSupport, Blocks.SPRUCE_PLANKS.defaultBlockState());
            rack(level, floor, AttachFace.FLOOR, Direction.NORTH, Blocks.OAK_SLAB, new ItemStack(Items.BEEF));
            rack(level, wall, AttachFace.WALL, Direction.NORTH, Blocks.BIRCH_SLAB,
                    new ItemStack(ForgeweaveItems.SOGGY_SPAGHETTI.get()));
            rack(level, ceiling, AttachFace.CEILING, Direction.NORTH, Blocks.DARK_OAK_SLAB, new ItemStack(Items.SALMON));

            // The connected row, filled the way a player does it: one click on the first rack.
            for (int i = 0; i < ROW_LENGTH; i++) {
                rack(level, base.offset(i, 0, ROW_Z), AttachFace.FLOOR, Direction.NORTH, Blocks.OAK_SLAB, ItemStack.EMPTY);
            }
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BEEF, ROW_LENGTH));
            if (level.getBlockEntity(base.offset(0, 0, ROW_Z)) instanceof DryingRackBlockEntity first) {
                first.interact(player, InteractionHand.MAIN_HAND);
            }
            if (level.getBlockEntity(base.offset(JADE_RACK, 0, ROW_Z)) instanceof DryingRackBlockEntity dried) {
                for (int t = 0; t < JADE_TICKS; t++) {
                    dried.serverTick();
                }
            }

            // Creative would swap the InventoryScreen for the creative one.
            player.setGameMode(GameType.SURVIVAL);
            player.getInventory().clearContent();
            int slot = 9;
            for (var jerky : ForgeweaveItems.JERKY) {
                player.getInventory().setItem(slot++, new ItemStack(jerky.get()));
            }
            player.getInventory().setItem(slot++, new ItemStack(ForgeweaveItems.HARD_SPAGHETTI.get()));
            player.getInventory().setItem(slot++, new ItemStack(ForgeweaveItems.SOGGY_SPAGHETTI.get()));
            player.getInventory().setItem(slot++, new ItemStack(ForgeweaveItems.COLD_SPAGHETTI.get()));
            player.getInventory().setItem(slot++, new ItemStack(ForgeweaveItems.MOMS_SPAGHETTI.get()));
            player.getInventory().setItem(slot++, MomsSpaghettiItem.withToppings(
                    new ItemStack(ForgeweaveItems.MOMS_SPAGHETTI.get()), new MomsSpaghettiItem.Toppings(true, false)));
            ItemStack done = MomsSpaghettiItem.withToppings(new ItemStack(ForgeweaveItems.MOMS_SPAGHETTI.get()),
                    new MomsSpaghettiItem.Toppings(true, true));
            done.setDamageValue(30);
            player.getInventory().setItem(slot++, done);
            int hotbar = 0;
            for (Block slab : List.of(Blocks.OAK_SLAB, Blocks.BIRCH_SLAB, Blocks.DARK_OAK_SLAB)) {
                ItemStack rack = new ItemStack(ForgeweaveItems.DRYING_RACK.get());
                rack.set(ForgeweaveDataComponents.TEXTURE.get(), BuiltInRegistries.BLOCK.getKey(slab));
                player.getInventory().setItem(hotbar++, rack);
            }
        });
    }

    private static void rack(ServerLevel level, BlockPos pos, AttachFace face, Direction facing, Block slab, ItemStack item) {
        BlockState state = ForgeweaveBlocks.DRYING_RACK.get().defaultBlockState()
                .setValue(FaceAttachedHorizontalDirectionalBlock.FACE, face)
                .setValue(FaceAttachedHorizontalDirectionalBlock.FACING, facing);
        level.setBlockAndUpdate(pos, state);
        if (level.getBlockEntity(pos) instanceof DryingRackBlockEntity rack) {
            rack.setTexture(slab);
            if (!item.isEmpty()) {
                rack.itemHandler().insertItem(DryingRackBlockEntity.SLOT_INPUT, item, false);
            }
        }
    }

    private static void check(Minecraft mc, BlockPos base, BiConsumer<String, Object[]> failCheck) {
        if (!(mc.level.getBlockEntity(base) instanceof DryingRackBlockEntity rack) || !rack.input().is(Items.BEEF)) {
            failCheck.accept("drying rack scene check FAILED: the floor rack at {} shows no drying beef",
                    new Object[] {base});
        }
    }

    private static void checkRow(Minecraft mc, BlockPos base, BiConsumer<String, Object[]> failCheck) {
        for (int i = 0; i < ROW_LENGTH; i++) {
            BlockPos pos = base.offset(i, 0, ROW_Z);
            if (!(mc.level.getBlockEntity(pos) instanceof DryingRackBlockEntity rack) || !rack.input().is(Items.BEEF)) {
                failCheck.accept("connected rack scene check FAILED: the row rack at {} holds no beef", new Object[] {pos});
            }
        }
    }

    private DryingRackHarnessCaptures() {}
}
