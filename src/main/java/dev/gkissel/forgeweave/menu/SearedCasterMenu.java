package dev.gkissel.forgeweave.menu;

import java.util.Arrays;

import javax.annotation.Nullable;

import io.netty.buffer.Unpooled;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import net.neoforged.neoforge.network.PacketDistributor;

import dev.gkissel.forgeweave.block.ForgeweaveBlocks;
import dev.gkissel.forgeweave.block.SearedCasterBlockEntity;
import dev.gkissel.forgeweave.caster.BlockSides;
import dev.gkissel.forgeweave.caster.CastRack;
import dev.gkissel.forgeweave.caster.CastTarget;
import dev.gkissel.forgeweave.caster.CasterInput;
import dev.gkissel.forgeweave.caster.CasterOutput;
import dev.gkissel.forgeweave.caster.CasterView;

/**
 * The seared Caster's menu: the cast rack, the input on the left, the output on the right and the
 * player's inventory below. Everything else on the screen is one {@link CasterView}, sent to the player
 * whenever it changes.
 *
 * <p>Whether an item may go in depends on the recipes and on the marked cast, so only the server
 * decides. The client may show a stack in a slot for a moment before the server hands it back.
 */
public class SearedCasterMenu extends AbstractContainerMenu {
    public static final int PANEL_WIDTH = 176;
    public static final int PANEL_HEIGHT = 200;
    /** The two side panels, left and right of the main one. */
    public static final int SIDE_WIDTH = 68;
    public static final int SIDE_HEIGHT = 80;
    public static final int SIDE_Y = 8;
    public static final int INPUT_PANEL_X = -SIDE_WIDTH - 1;
    public static final int OUTPUT_PANEL_X = PANEL_WIDTH + 1;

    public static final int RACK_X = 8;
    public static final int RACK_Y = 77;
    /** Where the side settings go: under the input panel, their right edges in line. */
    public static final int SETTINGS_RIGHT = INPUT_PANEL_X + SIDE_WIDTH;
    public static final int SETTINGS_Y = SIDE_Y + SIDE_HEIGHT + 1;
    private static final int SIDE_SLOT_X = 8;
    private static final int SIDE_SLOT_Y = 18;
    private static final int INVENTORY_X = 8;
    private static final int INVENTORY_Y = 117;
    private static final int HOTBAR_Y = 175;

    public static final int INPUT_START = CastRack.CASTS;
    public static final int OUTPUT_START = INPUT_START + CasterInput.SLOTS;
    private static final int PLAYER_START = OUTPUT_START + CasterOutput.SLOTS;

    /** Button ids: a rack position to mark as the default, then these. */
    public static final int OWN_INPUT_BUTTON = CastRack.POSITIONS;
    public static final int FROM_TANK_BUTTON = OWN_INPUT_BUTTON + 1;
    /** Plus one of {@link BlockSides}' own ids. */
    public static final int SIDES_BUTTON = FROM_TANK_BUTTON + 1;
    /** Plus the index of the tank fluid to cast. */
    public static final int PICK_FLUID_BUTTON = SIDES_BUTTON + BlockSides.BUTTONS;

    private static final double MAX_DISTANCE_SQR = 64.0D;

    private final ContainerLevelAccess access;
    private final Player player;
    /** {@code null} on the client. */
    @Nullable
    private final SearedCasterBlockEntity caster;
    private CasterView view = CasterView.EMPTY;
    private byte[] sent = {};

    /** Client side: throwaway containers that the slot sync fills. */
    public SearedCasterMenu(int containerId, Inventory playerInventory) {
        this(containerId, playerInventory, ContainerLevelAccess.NULL, null, new SimpleContainer(CastRack.CASTS) {
            @Override
            public int getMaxStackSize() {
                return 1;
            }
        }, new SimpleContainer(CasterInput.SLOTS), new SimpleContainer(CasterOutput.SLOTS));
    }

    public SearedCasterMenu(int containerId, Inventory playerInventory, ContainerLevelAccess access,
            SearedCasterBlockEntity caster) {
        this(containerId, playerInventory, access, caster, caster.rack(), caster.input(), caster.output());
    }

    private SearedCasterMenu(int containerId, Inventory playerInventory, ContainerLevelAccess access,
            @Nullable SearedCasterBlockEntity caster, Container rack, Container input, Container output) {
        super(ForgeweaveMenus.SEARED_CASTER.get(), containerId);
        this.access = access;
        this.caster = caster;
        this.player = playerInventory.player;
        for (int slot = 0; slot < CastRack.CASTS; slot++) {
            addSlot(new Slot(rack, slot, RACK_X + slot * 18, RACK_Y) {
                @Override
                public boolean mayPlace(ItemStack stack) {
                    return caster == null || caster.isCast(stack);
                }
            });
        }
        for (int slot = 0; slot < CasterInput.SLOTS; slot++) {
            int inputSlot = slot; // not "index", which Slot has a field of its own for
            addSlot(new Slot(input, slot, sideX(INPUT_PANEL_X, slot), sideY(slot)) {
                // A stack that belongs to an order can be taken out, but nothing can be added to it.
                @Override
                public boolean mayPlace(ItemStack stack) {
                    return caster == null ? !hasItem() || !view.target(inputSlot).isFixed()
                            : !caster.input().target(inputSlot).isFixed() && caster.canTake(stack, CastTarget.DEFAULT);
                }
            });
        }
        for (int slot = 0; slot < CasterOutput.SLOTS; slot++) {
            addSlot(new Slot(output, slot, sideX(OUTPUT_PANEL_X, slot), sideY(slot)) {
                @Override
                public boolean mayPlace(ItemStack stack) {
                    return false;
                }
            });
        }
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(playerInventory, col + row * 9 + 9, INVENTORY_X + col * 18, INVENTORY_Y + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlot(new Slot(playerInventory, col, INVENTORY_X + col * 18, HOTBAR_Y));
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

    /** Which rack position a slot of this menu is, or -1. */
    public static int rackPosition(int slot) {
        return slot >= 0 && slot < CastRack.CASTS ? slot : -1;
    }

    /** An empty-handed left click on a cast marks it as the default. Right click still picks it up. */
    @Override
    public void clicked(int slotId, int button, ContainerInput type, Player player) {
        int position = rackPosition(slotId);
        if (position >= 0 && type == ContainerInput.PICKUP && button == 0 && getCarried().isEmpty()
                && getSlot(slotId).hasItem()) {
            if (caster != null) {
                caster.rack().setDefault(position);
            }
            return;
        }
        super.clicked(slotId, button, type, player);
    }

    /** Only reached while {@link #stillValid} holds, which vanilla checks first: near enough, and still a Caster. */
    @Override
    public boolean clickMenuButton(Player player, int id) {
        if (caster == null || id < 0) {
            return false;
        }
        if (id < CastRack.POSITIONS) {
            caster.rack().setDefault(id);
        } else if (id == OWN_INPUT_BUTTON || id == FROM_TANK_BUTTON) {
            caster.setCastsFromTank(id == FROM_TANK_BUTTON);
        } else if (!caster.sides().press(id - SIDES_BUTTON)) {
            caster.pickTankFluid(id - PICK_FLUID_BUTTON);
        }
        return true;
    }

    /** Casts go to the rack, everything else to the input, and what's inside goes to the player. */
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
        if (!caster.isCast(stack) || !moveItemStackTo(stack, 0, INPUT_START, false)) {
            for (boolean empty : new boolean[] {false, true}) {
                for (int into = 0; into < CasterInput.SLOTS && !stack.isEmpty(); into++) {
                    if (caster.input().getItem(into).isEmpty() == empty && caster.canTake(stack, CastTarget.DEFAULT)) {
                        stack.shrink(caster.input().insert(into, stack, CastTarget.DEFAULT, false));
                    }
                }
            }
        }
        slot.setByPlayer(stack.isEmpty() ? ItemStack.EMPTY : stack);
        return ItemStack.EMPTY;
    }

    /** No double-click gathering out of the rack or into an order. */
    @Override
    public boolean canTakeItemForPickAll(ItemStack stack, Slot slot) {
        return slot.index >= INPUT_START && super.canTakeItemForPickAll(stack, slot);
    }

    @Override
    public void broadcastChanges() {
        super.broadcastChanges();
        if (caster == null || !(player instanceof ServerPlayer serverPlayer)
                || !serverPlayer.connection.hasChannel(CasterViewPayload.TYPE)) {
            return;
        }
        CasterView now = caster.view();
        RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), serverPlayer.registryAccess(),
                serverPlayer.connection.getConnectionType());
        byte[] encoded;
        try {
            CasterView.STREAM_CODEC.encode(buf, now);
            encoded = new byte[buf.readableBytes()];
            buf.readBytes(encoded);
        } finally {
            buf.release();
        }
        if (!Arrays.equals(encoded, sent)) {
            sent = encoded;
            PacketDistributor.sendToPlayer(serverPlayer, new CasterViewPayload(containerId, now));
        }
    }

    @Override
    public boolean stillValid(Player player) {
        return access.evaluate((level, pos) -> level.getBlockState(pos).is(ForgeweaveBlocks.SEARED_CASTER.get())
                && player.distanceToSqr(pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D) <= MAX_DISTANCE_SQR,
                true);
    }
}
