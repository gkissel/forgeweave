package dev.gkissel.forgeweave.fabric.gametest;

import static dev.gkissel.forgeweave.fabric.gametest.support.RealPlayer.check;
import static dev.gkissel.forgeweave.fabric.gametest.support.RealPlayer.part;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;

import dev.gkissel.forgeweave.block.ForgeweaveBlocks;
import dev.gkissel.forgeweave.client.ToolStationScreen;
import dev.gkissel.forgeweave.fabric.gametest.support.RealPlayer;
import dev.gkissel.forgeweave.item.ForgeweaveItems;
import dev.gkissel.forgeweave.item.PartItem;
import dev.gkissel.forgeweave.item.ToolItem;
import dev.gkissel.forgeweave.menu.ToolStationMenu;
import dev.gkissel.forgeweave.menu.ToolStationTabs;

/**
 * A player builds a pickaxe at the Tool Station, mines with it until it breaks and repairs it, all with the
 * mouse and the keyboard of a real client. Leaves a picture of each step.
 */
public final class PickaxeClientGameTest implements FabricClientGameTest {
    @Override
    public void runTest(ClientGameTestContext context) {
        context.getInput().resizeWindow(1920, 1080);
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            world.getServer().runCommand("time set noon");
            world.getServer().runCommand("gamemode survival @a");
            play(new RealPlayer(context, world.getServer(), ""));
        }
    }

    private static void play(RealPlayer player) {
        BlockPos feet = player.feet();
        BlockPos station = feet.relative(Direction.SOUTH, 2);
        BlockPos rock = feet.offset(2, 1, 1);
        player.onServer(server -> {
            server.level().setBlockAndUpdate(station, ForgeweaveBlocks.TOOL_STATION.get().defaultBlockState());
            for (int x = 1; x <= 3; x++) {
                for (int y = 0; y <= 2; y++) {
                    server.level().setBlockAndUpdate(feet.offset(2, y, x - 1), Blocks.STONE.defaultBlockState());
                }
            }
        });
        player.give(part(ForgeweaveItems.PART_PICKAXE_HEAD.get(), "stone"), part(ForgeweaveItems.PART_TOOL_BINDING.get(), "wood"),
                part(ForgeweaveItems.PART_TOOL_HANDLE.get(), "wood"), new ItemStack(Items.COBBLESTONE, 4));
        player.waitTicks(200); // the advancement toasts have gone
        player.lookAt(station);
        player.picture("01_tool_station");

        player.open(station, ToolStationScreen.class);
        player.press(ToolStationTabs.indexOfTool(ForgeweaveItems.TOOL_PICKAXE.get()));
        player.putIn(stack -> stack.getItem() instanceof PartItem);
        player.hover(ToolStationMenu.OUTPUT_SLOT, 176, 171);
        player.picture("02_pickaxe_built_at_the_station");
        player.takeOut(ToolStationMenu.OUTPUT_SLOT);
        player.close();
        player.hold(ForgeweaveItems.TOOL_PICKAXE.get());

        player.startMining(rock);
        player.picture("03_mining_stone");
        player.finishMining(rock, 200);
        check("mining must cost durability", player.held().getDamageValue() >= 1);

        player.onServer(server -> server.getMainHandItem().setDamageValue(126));
        player.mine(rock.below(), 200);
        check("the pickaxe must be broken", ToolItem.isBroken(player.held()));
        player.picture("04_worn_out");

        player.open(station, ToolStationScreen.class);
        player.press(ToolStationTabs.REPAIR);
        player.putIn(ForgeweaveItems.TOOL_PICKAXE.get());
        player.putIn(Items.COBBLESTONE);
        player.hover(ToolStationMenu.OUTPUT_SLOT, 176, 171);
        player.picture("05_repair_at_the_station");
        player.takeOut(ToolStationMenu.OUTPUT_SLOT);
        player.close();
        player.hold(ForgeweaveItems.TOOL_PICKAXE.get());
        check("the pickaxe must be repaired", !ToolItem.isBroken(player.held()));
        player.picture("06_repaired");
    }
}
