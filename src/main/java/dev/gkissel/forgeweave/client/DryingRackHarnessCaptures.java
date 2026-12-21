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

    private record Shot(String fileName, double x, double y, double z, float yaw, float pitch) {}

    private static final int SETTLE_TICKS = 40;
    private static final int SPACING = 3;

    private static final List<Shot> SHOTS = List.of(
            new Shot("drying_rack_all", 3.5, 2.6, -3.2, 0.0F, 20.0F),
            new Shot("drying_rack_floor", 0.5, 1.6, -1.6, 0.0F, 30.0F),
            new Shot("drying_rack_wall", 3.5, 2.2, -1.6, 0.0F, 15.0F),
            new Shot("drying_rack_ceiling", 6.5, 1.4, -1.6, 0.0F, -10.0F));

    private static int index;
    private static int ticks;

    /** @return whether every shot is taken */
    static boolean tick(Minecraft mc, BlockPos origin, BiConsumer<String, Object[]> failCheck) {
        BlockPos base = origin.offset(-3, 0, 4);
        if (index == 0 && ticks == 0) {
            stage(mc, base);
        }
        ticks++;
        mc.options.hideGui = true;
        if (index < SHOTS.size()) {
            Shot shot = SHOTS.get(index);
            ArmorStand camera = new ArmorStand(mc.level, base.getX() + shot.x(), base.getY() + shot.y() - 1.62,
                    base.getZ() + shot.z());
            camera.setInvisible(true);
            camera.moveTo(camera.getX(), camera.getY(), camera.getZ(), shot.yaw(), shot.pitch());
            camera.yHeadRot = shot.yaw();
            camera.yHeadRotO = shot.yaw();
            camera.setXRot(shot.pitch());
            camera.xRotO = shot.pitch();
            mc.setCameraEntity(camera);
            if (ticks < SETTLE_TICKS) {
                return false;
            }
            if (index == 0) {
                check(mc, base, failCheck);
            }
            ScreenshotHarness.capture(mc, shot.fileName());
            ticks = 0;
            index++;
            return false;
        }
        // The inventory shot: survival inventory, so the items sit in plain slots.
        if (ticks == 1) {
            mc.setCameraEntity(mc.player);
            mc.options.hideGui = false;
            mc.setScreen(new InventoryScreen(mc.player));
        }
        if (ticks < SETTLE_TICKS) {
            return false;
        }
        ScreenshotHarness.capture(mc, "drying_rack_items");
        mc.setScreen(null);
        return true;
    }

    private static void stage(Minecraft mc, BlockPos base) {
        var server = mc.getSingleplayerServer();
        server.execute(() -> {
            ServerPlayer player = server.getPlayerList().getPlayers().get(0);
            ServerLevel level = player.serverLevel();
            for (int dx = -1; dx <= 3 * SPACING; dx++) {
                for (int dy = 0; dy <= 4; dy++) {
                    for (int dz = -4; dz <= 2; dz++) {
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
            rack.itemHandler().insertItem(DryingRackBlockEntity.SLOT_INPUT, item, false);
        }
    }

    private static void check(Minecraft mc, BlockPos base, BiConsumer<String, Object[]> failCheck) {
        if (!(mc.level.getBlockEntity(base) instanceof DryingRackBlockEntity rack) || !rack.input().is(Items.BEEF)) {
            failCheck.accept("drying rack scene check FAILED: the floor rack at {} shows no drying beef",
                    new Object[] {base});
        }
    }

    private DryingRackHarnessCaptures() {}
}
