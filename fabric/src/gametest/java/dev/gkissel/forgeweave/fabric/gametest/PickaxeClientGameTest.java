package dev.gkissel.forgeweave.fabric.gametest;

import java.util.function.Predicate;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.block.ForgeweaveBlocks;
import dev.gkissel.forgeweave.client.ToolStationScreen;
import dev.gkissel.forgeweave.item.ForgeweaveDataComponents;
import dev.gkissel.forgeweave.item.ForgeweaveItems;
import dev.gkissel.forgeweave.item.ToolItem;
import dev.gkissel.forgeweave.menu.ToolStationMenu;
import dev.gkissel.forgeweave.menu.ToolStationTabs;

/**
 * A player builds a pickaxe at the Tool Station, mines with it until it breaks and repairs it, all with the
 * mouse and the keyboard of a real client, in singleplayer and on a dedicated server. Leaves a picture of each step.
 */
public final class PickaxeClientGameTest implements FabricClientGameTest {
    private ClientGameTestContext context;
    private TestServerContext server;
    private String pictures = "";

    @Override
    public void runTest(ClientGameTestContext context) {
        this.context = context;
        context.getInput().resizeWindow(1920, 1080);
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            server = world.getServer();
            play();
        }
        // Again on a dedicated server, where everything goes over the network.
        pictures = "server_";
        try (TestDedicatedServerContext dedicated = context.worldBuilder().createServer();
                TestDedicatedServerConnection connection = dedicated.connect()) {
            connection.waitForChunksRender();
            server = dedicated;
            play();
        }
    }

    private void play() {
        server.runCommand("time set noon");
        server.runCommand("gamemode survival @a");
        BlockPos feet = context.computeOnClient(client -> client.player.blockPosition());
        BlockPos station = feet.relative(Direction.SOUTH, 2);
        BlockPos rock = feet.offset(2, 1, 1);
        server.runOnServer(running -> {
            ServerPlayer player = running.getPlayerList().getPlayers().getFirst();
            player.level().setBlockAndUpdate(station, ForgeweaveBlocks.TOOL_STATION.get().defaultBlockState());
            for (int x = 1; x <= 3; x++) {
                for (int y = 0; y <= 2; y++) {
                    player.level().setBlockAndUpdate(feet.offset(2, y, x - 1), Blocks.STONE.defaultBlockState());
                }
            }
            player.getInventory().add(part(ForgeweaveItems.PART_PICKAXE_HEAD.get(), "stone"));
            player.getInventory().add(part(ForgeweaveItems.PART_TOOL_BINDING.get(), "wood"));
            player.getInventory().add(part(ForgeweaveItems.PART_TOOL_HANDLE.get(), "wood"));
            player.getInventory().add(new ItemStack(Items.COBBLESTONE, 4));
        });
        context.waitTicks(200); // the advancement toasts have gone
        lookAt(station);
        picture("01_tool_station");

        openStation(station);
        selectTab(ToolStationTabs.indexOfTool(ForgeweaveItems.TOOL_PICKAXE.get()));
        quickMove(slot -> slot.getItem().getItem() instanceof dev.gkissel.forgeweave.item.PartItem);
        context.waitTicks(5);
        hover(ToolStationMenu.OUTPUT_SLOT);
        picture("02_pickaxe_built_at_the_station");
        quickMove(slot -> slot.index == ToolStationMenu.OUTPUT_SLOT);
        closeScreen();
        check("the pickaxe must be in the inventory", pickaxeSlot() >= 0);
        context.runOnClient(client -> client.player.getInventory().setSelectedSlot(pickaxeSlot(client.player.getInventory())));
        context.waitTicks(20);

        lookAt(rock);
        context.getInput().holdKey(options -> options.keyAttack);
        context.waitTicks(6);
        picture("03_mining_stone");
        context.waitFor(client -> client.level.getBlockState(rock).isAir(), 200);
        context.getInput().releaseKey(options -> options.keyAttack);
        context.waitTicks(10);
        check("mining must cost durability", held().getDamageValue() >= 1);

        server.runOnServer(running -> running.getPlayerList().getPlayers().getFirst().getMainHandItem().setDamageValue(126));
        context.waitTicks(5);
        BlockPos next = rock.below();
        lookAt(next);
        context.getInput().holdKey(options -> options.keyAttack);
        context.waitFor(client -> client.level.getBlockState(next).isAir(), 200);
        context.getInput().releaseKey(options -> options.keyAttack);
        context.waitTicks(10);
        check("the pickaxe must be broken", ToolItem.isBroken(held()));
        picture("04_worn_out");

        lookAt(station);
        openStation(station);
        selectTab(ToolStationTabs.REPAIR);
        quickMove(slot -> slot.getItem().is(ForgeweaveItems.TOOL_PICKAXE.get()) && slot.index > ToolStationMenu.OUTPUT_SLOT);
        quickMove(slot -> slot.getItem().is(Items.COBBLESTONE) && slot.index > ToolStationMenu.OUTPUT_SLOT);
        context.waitTicks(5);
        hover(ToolStationMenu.OUTPUT_SLOT);
        picture("05_repair_at_the_station");
        quickMove(slot -> slot.index == ToolStationMenu.OUTPUT_SLOT);
        closeScreen();
        context.runOnClient(client -> client.player.getInventory().setSelectedSlot(pickaxeSlot(client.player.getInventory())));
        context.waitTicks(20);
        check("the pickaxe must be repaired", !ToolItem.isBroken(held()));
        picture("06_repaired");
    }

    private static ItemStack part(Item item, String material) {
        ItemStack stack = new ItemStack(item);
        stack.set(ForgeweaveDataComponents.MATERIAL.get(), Identifier.fromNamespaceAndPath(Forgeweave.MODID, material));
        return stack;
    }

    private void lookAt(BlockPos pos) {
        context.getInput().lookAt(pos);
        context.waitTicks(3);
    }

    private void openStation(BlockPos station) {
        context.getInput().pressKey(options -> options.keyUse);
        context.waitForScreen(ToolStationScreen.class);
        context.waitTicks(5);
    }

    private void selectTab(int tab) {
        context.runOnClient(client -> {
            client.player.containerMenu.clickMenuButton(client.player, tab);
            client.gameMode.handleInventoryButtonClick(client.player.containerMenu.containerId, tab);
        });
        context.waitTicks(5);
    }

    private void closeScreen() {
        context.runOnClient(client -> client.player.closeContainer());
        context.waitTicks(5);
    }

    /** Shift-clicks every slot of the open menu that matches. */
    private void quickMove(Predicate<Slot> which) {
        context.runOnClient(client -> {
            var menu = client.player.containerMenu;
            for (Slot slot : java.util.List.copyOf(menu.slots)) {
                if (slot.hasItem() && which.test(slot)) {
                    client.gameMode.handleContainerInput(menu.containerId, slot.index, 0, ContainerInput.QUICK_MOVE, client.player);
                }
            }
        });
        context.waitTicks(3);
    }

    /** Rests the pointer on a slot, for its tooltip. */
    private void hover(int slot) {
        double[] point = context.computeOnClient(client -> {
            ToolStationScreen screen = (ToolStationScreen) client.gui.screen();
            Slot target = screen.getMenu().getSlot(slot);
            double scale = client.getWindow().getGuiScale();
            return new double[] {((screen.width - 176) / 2.0 + target.x + 8) * scale, ((screen.height - 171) / 2.0 + target.y + 8) * scale};
        });
        context.getInput().setCursorPos(point[0], point[1]);
        context.waitTicks(3);
    }

    private static int pickaxeSlot(net.minecraft.world.entity.player.Inventory inventory) {
        for (int slot = 0; slot < 9; slot++) {
            if (inventory.getItem(slot).is(ForgeweaveItems.TOOL_PICKAXE.get())) {
                return slot;
            }
        }
        return -1;
    }

    private int pickaxeSlot() {
        return context.computeOnClient(client -> pickaxeSlot(client.player.getInventory()));
    }

    private ItemStack held() {
        return context.computeOnClient(client -> client.player.getMainHandItem());
    }

    private void picture(String name) {
        context.takeScreenshot(pictures + name);
    }

    private static void check(String what, boolean holds) {
        if (!holds) {
            throw new AssertionError(what);
        }
    }
}
