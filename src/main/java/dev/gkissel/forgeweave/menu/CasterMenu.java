package dev.gkissel.forgeweave.menu;

import java.util.List;

import javax.annotation.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import net.neoforged.neoforge.network.PacketDistributor;

import dev.gkissel.forgeweave.block.CasterBlockEntity;
import dev.gkissel.forgeweave.caster.BlockSides;
import dev.gkissel.forgeweave.caster.CastTarget;
import dev.gkissel.forgeweave.caster.CasterInput;
import dev.gkissel.forgeweave.caster.CasterOutput;
import dev.gkissel.forgeweave.caster.CasterView;

/**
 * A Caster's menu: the input on the left, the output on the right and the player's inventory below.
 * Everything else on the screen is one {@link CasterView}, sent to the player whenever it changes, and the
 * list of casts, which is sent when the menu opens and again when recipes or the configuration change it.
 *
 * <p>Whether an item may go in depends on the recipes and on the selected cast, so only the server
 * decides. The client may show a stack in a slot for a moment before the server hands it back.
 */
public abstract class CasterMenu extends AbstractContainerMenu {
    public static final int PANEL_WIDTH = 176;
    public static final int PANEL_HEIGHT = 200;
    /** The two side panels, left and right of the main one. */
    public static final int SIDE_WIDTH = 68;
    public static final int SIDE_HEIGHT = 80;
    public static final int SIDE_Y = 8;
    public static final int INPUT_PANEL_X = -SIDE_WIDTH - 1;
    public static final int OUTPUT_PANEL_X = PANEL_WIDTH + 1;

    /** Where the side settings go: under the input panel, their right edges in line. */
    public static final int SETTINGS_RIGHT = INPUT_PANEL_X + SIDE_WIDTH;
    public static final int SETTINGS_Y = SIDE_Y + SIDE_HEIGHT + 1;
    private static final int SIDE_SLOT_X = 8;
    private static final int SIDE_SLOT_Y = 18;
    private static final int INVENTORY_X = 8;
    private static final int INVENTORY_Y = 117;
    private static final int HOTBAR_Y = 175;

    public static final int INPUT_START = 0;
    public static final int OUTPUT_START = INPUT_START + CasterInput.SLOTS;
    private static final int PLAYER_START = OUTPUT_START + CasterOutput.SLOTS;

    /** Plus one of {@link BlockSides}' own ids. */
    public static final int SIDES_BUTTON = 0;
    /** From here on the ids mean something to one kind of Caster only. */
    protected static final int OWN_BUTTONS = SIDES_BUTTON + BlockSides.BUTTONS;

    private static final double MAX_DISTANCE_SQR = 64.0D;

    private final ContainerLevelAccess access;
    private final Player player;
    /** {@code null} on the client. */
    @Nullable
    private final CasterBlockEntity caster;
    private CasterView view = CasterView.EMPTY;
    /** On the server, the list the player was sent last. */
    private List<CastTarget> casts = List.of();
    private final ViewSender<CasterView> sender = new ViewSender<>(CasterView.STREAM_CODEC);

    /** Client side: throwaway containers that the slot sync fills. */
    protected CasterMenu(MenuType<?> type, int containerId, Inventory playerInventory) {
        this(type, containerId, playerInventory, ContainerLevelAccess.NULL, null,
                new SimpleContainer(CasterInput.SLOTS), new SimpleContainer(CasterOutput.SLOTS));
    }

    protected CasterMenu(MenuType<?> type, int containerId, Inventory playerInventory, ContainerLevelAccess access,
            CasterBlockEntity caster) {
        this(type, containerId, playerInventory, access, caster, caster.input(), caster.output());
    }

    private CasterMenu(MenuType<?> type, int containerId, Inventory playerInventory, ContainerLevelAccess access,
            @Nullable CasterBlockEntity caster, Container input, Container output) {
        super(type, containerId);
        this.access = access;
        this.caster = caster;
        this.player = playerInventory.player;
        for (int slot = 0; slot < CasterInput.SLOTS; slot++) {
            int inputSlot = slot; // not "index", which Slot has a field of its own for
            addSlot(new Slot(input, slot, sideX(INPUT_PANEL_X, slot), sideY(slot), Slot.Section.INPUT) {
                // A stack that belongs to an order can be taken out, but nothing can be added to it.
                @Override
                public boolean mayPlace(ItemStack stack) {
                    return caster == null ? !hasItem() || !view.target(inputSlot).isFixed()
                            : !caster.input().target(inputSlot).isFixed() && caster.canTake(stack, CastTarget.DEFAULT);
                }
            });
        }
        for (int slot = 0; slot < CasterOutput.SLOTS; slot++) {
            addSlot(new Slot(output, slot, sideX(OUTPUT_PANEL_X, slot), sideY(slot), Slot.Section.RESULT) {
                @Override
                public boolean mayPlace(ItemStack stack) {
                    return false;
                }
            });
        }
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(playerInventory, col + row * 9 + 9, INVENTORY_X + col * 18, INVENTORY_Y + row * 18, Slot.Section.INVENTORY));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlot(new Slot(playerInventory, col, INVENTORY_X + col * 18, HOTBAR_Y, Slot.Section.HOTBAR));
        }
    }

    private static int sideX(int panelX, int slot) {
        return panelX + SIDE_SLOT_X + slot % 3 * 18;
    }

    private static int sideY(int slot) {
        return SIDE_Y + SIDE_SLOT_Y + slot / 3 * 18;
    }

    public CasterView view() {
        return view;
    }

    void setView(CasterView view) {
        this.view = view;
    }

    /** Every cast to choose from, in the order to show them. Empty on the client until the server has said. */
    public List<CastTarget> casts() {
        return casts;
    }

    void setCasts(List<CastTarget> casts) {
        this.casts = casts;
    }

    /**
     * Selects a cast on the server. The request comes from a client, so it only counts while that player is
     * near enough to use the block, and {@link CasterBlockEntity#selectCast} refuses a cast it doesn't have.
     */
    boolean selectCast(Player player, CastTarget cast) {
        return caster != null && !player.isSpectator() && stillValid(player) && caster.selectCast(cast);
    }

    /** Only reached while {@link #stillValid} holds, which vanilla checks first: near enough, and still a Caster. */
    @Override
    public boolean clickMenuButton(Player player, int id) {
        if (caster == null || id < 0) {
            return false;
        }
        if (!caster.sides().press(id - SIDES_BUTTON)) {
            pressOwn(id);
        }
        return true;
    }

    /** Does what a button only this kind of Caster has says. Server side; the id comes from a client. */
    protected abstract void pressOwn(int id);

    /** What the selected cast takes goes to the input, and what's inside goes to the player. */
    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = slots.get(index);
        if (caster == null || !slot.hasItem()) {
            return ItemStack.EMPTY; // the server moves the items and tells the client
        }
        ItemStack stack = slot.getItem();
        if (index < PLAYER_START) {
            ItemStack before = stack.copy();
            if (!moveItemStackTo(stack, PLAYER_START, slots.size(), true)) {
                return ItemStack.EMPTY;
            }
            slot.setByPlayer(stack.isEmpty() ? ItemStack.EMPTY : stack);
            slot.onTake(player, before);
            return ItemStack.EMPTY;
        }
        for (boolean empty : new boolean[] {false, true}) {
            for (int into = 0; into < CasterInput.SLOTS && !stack.isEmpty(); into++) {
                if (caster.input().getItem(into).isEmpty() == empty && caster.canTake(stack, CastTarget.DEFAULT)
                        && (!empty || caster.mayOpenSlot(stack))) {
                    stack.shrink(caster.input().insert(into, stack, CastTarget.DEFAULT, false));
                }
            }
        }
        slot.setByPlayer(stack.isEmpty() ? ItemStack.EMPTY : stack);
        return ItemStack.EMPTY;
    }

    /** Whether {@code player} is near enough to use the block at {@code pos}. */
    public static boolean isInReach(Player player, BlockPos pos) {
        return player.distanceToSqr(pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D) <= MAX_DISTANCE_SQR;
    }

    @Override
    public void broadcastChanges() {
        super.broadcastChanges();
        if (caster != null && player instanceof ServerPlayer serverPlayer && serverPlayer.connection.hasChannel(CasterViewPayload.TYPE)) {
            if (casts != caster.casts()) {
                casts = caster.casts();
                PacketDistributor.sendToPlayer(serverPlayer, new CasterCastsPayload(containerId, casts));
            }
            sender.send(serverPlayer, caster.view(), now -> new CasterViewPayload(containerId, now));
        }
    }

    @Override
    public boolean stillValid(Player player) {
        return access.evaluate((level, pos) -> caster != null && !caster.isRemoved()
                && isInReach(player, pos), true);
    }
}
