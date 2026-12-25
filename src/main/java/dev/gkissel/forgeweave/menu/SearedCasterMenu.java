package dev.gkissel.forgeweave.menu;

import javax.annotation.Nullable;

import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ContainerLevelAccess;

import dev.gkissel.forgeweave.block.SearedCasterBlockEntity;

/** The seared Caster's menu, which adds the choice between its input and the multiblock's tank. */
public class SearedCasterMenu extends CasterMenu {
    public static final int OWN_INPUT_BUTTON = OWN_BUTTONS;
    public static final int FROM_TANK_BUTTON = OWN_INPUT_BUTTON + 1;
    /** Plus the index of the tank fluid to cast. */
    public static final int PICK_FLUID_BUTTON = FROM_TANK_BUTTON + 1;

    /** {@code null} on the client. */
    @Nullable
    private final SearedCasterBlockEntity caster;

    /** Client side. */
    public SearedCasterMenu(int containerId, Inventory playerInventory) {
        super(ForgeweaveMenus.SEARED_CASTER.get(), containerId, playerInventory);
        this.caster = null;
    }

    public SearedCasterMenu(int containerId, Inventory playerInventory, ContainerLevelAccess access,
            SearedCasterBlockEntity caster) {
        super(ForgeweaveMenus.SEARED_CASTER.get(), containerId, playerInventory, access, caster);
        this.caster = caster;
    }

    @Override
    protected void pressOwn(int id) {
        if (id == OWN_INPUT_BUTTON || id == FROM_TANK_BUTTON) {
            caster.setCastsFromTank(id == FROM_TANK_BUTTON);
        } else {
            caster.pickTankFluid(id - PICK_FLUID_BUTTON);
        }
    }
}
