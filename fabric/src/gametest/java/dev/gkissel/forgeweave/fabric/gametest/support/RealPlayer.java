package dev.gkissel.forgeweave.fabric.gametest.support;

import java.util.List;
import java.util.function.Predicate;

import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.item.ForgeweaveDataComponents;

/** A player at the mouse and the keyboard of a real client, for the tests that play the game. */
public final class RealPlayer {
    private final ClientGameTestContext context;
    private final TestServerContext server;
    private final String pictures;

    /** @param pictures what the names of the pictures start with */
    public RealPlayer(ClientGameTestContext context, TestServerContext server, String pictures) {
        this.context = context;
        this.server = server;
        this.pictures = pictures;
    }

    public void onServer(java.util.function.Consumer<ServerPlayer> action) {
        server.runOnServer(running -> action.accept(running.getPlayerList().getPlayers().getFirst()));
        context.waitTicks(3);
    }

    /** Waits until {@code done} holds on the server, and fails after {@code ticks}. */
    public void waitFor(String what, Predicate<ServerPlayer> done, int ticks) {
        for (int waited = 0; !server.computeOnServer(running -> done.test(running.getPlayerList().getPlayers().getFirst())); waited++) {
            if (waited >= ticks) {
                picture("failed");
                throw new AssertionError("waited " + ticks + " ticks for " + what);
            }
            context.waitTick();
        }
        context.waitTicks(3);
    }

    public BlockPos feet() {
        return context.computeOnClient(client -> client.player.blockPosition());
    }

    public void give(ItemStack... stacks) {
        onServer(player -> {
            for (ItemStack stack : stacks) {
                player.getInventory().add(stack.copy());
            }
        });
    }

    /** A part of one of Forgeweave's materials. */
    public static ItemStack part(Item item, String material) {
        ItemStack stack = new ItemStack(item);
        stack.set(ForgeweaveDataComponents.MATERIAL.get(), Identifier.fromNamespaceAndPath(Forgeweave.MODID, material));
        return stack;
    }

    /** Walks nowhere: puts the player on {@code pos}. */
    public void standAt(BlockPos pos) {
        server.runCommand("tp @a " + (pos.getX() + 0.5) + " " + pos.getY() + " " + (pos.getZ() + 0.5));
        context.waitTicks(5);
    }

    public void lookAt(BlockPos pos) {
        context.getInput().lookAt(pos);
        context.waitTicks(3);
    }

    /** Takes the first matching item in hand. */
    public void hold(Predicate<ItemStack> which) {
        onServer(player -> {
            Inventory inventory = player.getInventory();
            int from = find(inventory, which);
            check("no such item to hold", from >= 0);
            if (!Inventory.isHotbarSlot(from)) {
                ItemStack other = inventory.getItem(8);
                inventory.setItem(8, inventory.getItem(from));
                inventory.setItem(from, other);
            }
        });
        context.waitTicks(2);
        context.runOnClient(client -> client.player.getInventory().setSelectedSlot(
                find(client.player.getInventory(), which)));
        context.waitTicks(20); // the hand has come up
    }

    public void hold(Item item) {
        hold(stack -> stack.is(item));
    }

    private static int find(Inventory inventory, Predicate<ItemStack> which) {
        for (int slot = 0; slot < Inventory.INVENTORY_SIZE; slot++) {
            if (which.test(inventory.getItem(slot))) {
                return slot;
            }
        }
        return -1;
    }

    public ItemStack held() {
        return context.computeOnClient(client -> client.player.getMainHandItem());
    }

    public boolean has(Predicate<ItemStack> which) {
        return context.computeOnClient(client -> find(client.player.getInventory(), which) >= 0);
    }

    /** Right-clicks a block. */
    public void use(BlockPos pos) {
        lookAt(pos);
        context.getInput().pressKey(options -> options.keyUse);
        context.waitTicks(6);
    }

    public void open(BlockPos pos, Class<? extends Screen> screen) {
        lookAt(pos);
        context.getInput().pressKey(options -> options.keyUse);
        context.waitForScreen(screen);
        context.waitTicks(5);
    }

    public void close() {
        context.runOnClient(client -> client.player.closeContainer());
        context.waitTicks(5);
    }

    /** Presses one of the open menu's own buttons, such as a tab or a pattern. */
    public void press(int button) {
        context.runOnClient(client -> {
            client.player.containerMenu.clickMenuButton(client.player, button);
            client.gameMode.handleInventoryButtonClick(client.player.containerMenu.containerId, button);
        });
        context.waitTicks(5);
    }

    /** Shift-clicks every slot of the open menu that matches. */
    public void quickMove(Predicate<Slot> which) {
        context.runOnClient(client -> {
            var menu = client.player.containerMenu;
            for (Slot slot : List.copyOf(menu.slots)) {
                if (slot.hasItem() && which.test(slot)) {
                    client.gameMode.handleContainerInput(menu.containerId, slot.index, 0, ContainerInput.QUICK_MOVE, client.player);
                }
            }
        });
        context.waitTicks(5);
    }

    /** Shift-clicks a matching item from the player's own slots into the station. */
    public void putIn(Predicate<ItemStack> which) {
        quickMove(slot -> slot.container instanceof Inventory && which.test(slot.getItem()));
    }

    public void putIn(Item item) {
        putIn(stack -> stack.is(item));
    }

    /** Shift-clicks one of the station's slots out. */
    public void takeOut(int index) {
        quickMove(slot -> slot.index == index);
    }

    /** Picks up what a slot holds, once, and puts it down in the inventory. A shift-click would craft all it can. */
    public void takeOnce(int index) {
        context.runOnClient(client -> {
            var menu = client.player.containerMenu;
            client.gameMode.handleContainerInput(menu.containerId, index, 0, ContainerInput.PICKUP, client.player);
        });
        context.waitTicks(3);
        context.runOnClient(client -> {
            var menu = client.player.containerMenu;
            Slot free = menu.slots.stream().filter(slot -> slot.container instanceof Inventory && !slot.hasItem()).findFirst().orElseThrow();
            client.gameMode.handleContainerInput(menu.containerId, free.index, 0, ContainerInput.PICKUP, client.player);
        });
        context.waitTicks(3);
    }

    /** Rests the pointer on a slot, for its tooltip. */
    public void hover(int slot, int panelWidth, int panelHeight) {
        double[] point = context.computeOnClient(client -> {
            AbstractContainerScreen<?> screen = (AbstractContainerScreen<?>) client.screen;
            Slot target = screen.getMenu().getSlot(slot);
            double scale = client.getWindow().getGuiScale();
            return new double[] {((screen.width - panelWidth) / 2.0 + target.x + 8) * scale,
                    ((screen.height - panelHeight) / 2.0 + target.y + 8) * scale};
        });
        context.getInput().setCursorPos(point[0], point[1]);
        context.waitTicks(3);
    }

    /** Holds the attack key on a block until it breaks. */
    public void mine(BlockPos pos, int ticks) {
        startMining(pos);
        finishMining(pos, ticks);
    }

    public void startMining(BlockPos pos) {
        lookAt(pos);
        context.getInput().holdKey(options -> options.keyAttack);
        context.waitTicks(6);
    }

    public void finishMining(BlockPos pos, int ticks) {
        try {
            context.waitFor(client -> client.level.getBlockState(pos).isAir(), ticks);
        } finally {
            context.getInput().releaseKey(options -> options.keyAttack);
        }
        context.waitTicks(10);
    }

    public BlockState blockAt(BlockPos pos) {
        return context.computeOnClient(client -> client.level.getBlockState(pos));
    }

    public void waitTicks(int ticks) {
        context.waitTicks(ticks);
    }

    public void picture(String name) {
        context.runOnClient(client -> client.getToastManager().clear()); // they cover the tooltips
        context.waitTicks(1);
        context.takeScreenshot(pictures + name);
    }

    public static void check(String what, boolean holds) {
        if (!holds) {
            throw new AssertionError(what);
        }
    }
}
