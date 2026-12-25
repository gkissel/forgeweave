package dev.gkissel.forgeweave.menu;

import javax.annotation.Nullable;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.item.ItemStack;

import dev.gkissel.forgeweave.block.CasterBlockEntity;
import dev.gkissel.forgeweave.block.CasterHubBlockEntity;
import dev.gkissel.forgeweave.caster.BlockSides;
import dev.gkissel.forgeweave.caster.CasterHubView;

/** The Caster Hub's menu (issue #986). It has no slots, because the Hub holds nothing. */
public class CasterHubMenu extends AbstractContainerMenu {
    public static final int EVENLY_BUTTON = 0;
    public static final int FILL_FIRST_BUTTON = 1;
    /** Plus one of {@link BlockSides}' own ids. */
    public static final int SIDES_BUTTON = 2;
    /** Plus the row of the Caster to open. */
    public static final int OPEN_BUTTON = SIDES_BUTTON + BlockSides.BUTTONS;

    private final ContainerLevelAccess access;
    private final Player player;
    /** {@code null} on the client. */
    @Nullable
    private final CasterHubBlockEntity hub;
    private final ViewSender<CasterHubView> sender = new ViewSender<>(CasterHubView.STREAM_CODEC);
    /** On the server, what the player was last sent. A row number from the client means a row of this. */
    private CasterHubView view = CasterHubView.EMPTY;

    /** Client side. */
    public CasterHubMenu(int containerId, Inventory playerInventory) {
        this(containerId, playerInventory, ContainerLevelAccess.NULL, null);
    }

    public CasterHubMenu(int containerId, Inventory playerInventory, ContainerLevelAccess access, @Nullable CasterHubBlockEntity hub) {
        super(ForgeweaveMenus.CASTER_HUB.get(), containerId);
        this.access = access;
        this.player = playerInventory.player;
        this.hub = hub;
    }

    public CasterHubView view() {
        return view;
    }

    void setView(CasterHubView view) {
        this.view = view;
    }

    /** Only reached while {@link #stillValid} holds, which vanilla checks first. The id comes from a client. */
    @Override
    public boolean clickMenuButton(Player player, int id) {
        if (hub == null || id < 0) {
            return false;
        }
        if (id == EVENLY_BUTTON || id == FILL_FIRST_BUTTON) {
            hub.setFillsFirst(id == FILL_FIRST_BUTTON);
        } else if (!hub.sides().press(id - SIDES_BUTTON)) {
            open(player, id - OPEN_BUTTON);
        }
        return true;
    }

    /** Opens a Caster's own screen, if it is still one of the Hub's and near enough to be opened by hand. */
    private void open(Player player, int row) {
        if (row >= view.rows().size()) {
            return;
        }
        for (CasterBlockEntity caster : hub.casters()) {
            if (caster.getBlockPos().equals(view.rows().get(row).pos()) && CasterMenu.isInReach(player, caster.getBlockPos())) {
                player.openMenu(caster);
                return;
            }
        }
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        return ItemStack.EMPTY;
    }

    @Override
    public void broadcastChanges() {
        super.broadcastChanges();
        if (hub != null) {
            view = hub.view(player);
            if (player instanceof ServerPlayer serverPlayer && serverPlayer.connection.hasChannel(CasterHubViewPayload.TYPE)) {
                sender.send(serverPlayer, view, now -> new CasterHubViewPayload(containerId, now));
            }
        }
    }

    @Override
    public boolean stillValid(Player player) {
        return access.evaluate((level, pos) -> hub != null && !hub.isRemoved() && CasterMenu.isInReach(player, pos), true);
    }
}
