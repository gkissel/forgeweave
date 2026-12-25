package dev.gkissel.forgeweave.menu;

import javax.annotation.Nullable;

import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ContainerLevelAccess;

import dev.gkissel.forgeweave.block.AlloyCasterBlockEntity;

/** The Alloy Caster's menu, which adds the choice of alloy. */
public class AlloyCasterMenu extends CasterMenu {
    public static final int PREVIOUS_ALLOY_BUTTON = OWN_BUTTONS;
    public static final int NEXT_ALLOY_BUTTON = PREVIOUS_ALLOY_BUTTON + 1;

    /** {@code null} on the client. */
    @Nullable
    private final AlloyCasterBlockEntity caster;

    /** Client side. */
    public AlloyCasterMenu(int containerId, Inventory playerInventory) {
        super(ForgeweaveMenus.ALLOY_CASTER.get(), containerId, playerInventory);
        this.caster = null;
    }

    public AlloyCasterMenu(int containerId, Inventory playerInventory, ContainerLevelAccess access,
            AlloyCasterBlockEntity caster) {
        super(ForgeweaveMenus.ALLOY_CASTER.get(), containerId, playerInventory, access, caster);
        this.caster = caster;
    }

    @Override
    protected void pressOwn(int id) {
        if (id == PREVIOUS_ALLOY_BUTTON || id == NEXT_ALLOY_BUTTON) {
            caster.turnTo(id == NEXT_ALLOY_BUTTON ? 1 : -1);
        }
    }
}
