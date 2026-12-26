package dev.gkissel.forgeweave.menu;

import javax.annotation.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

import net.neoforged.neoforge.fluids.FluidStack;

import dev.gkissel.forgeweave.block.EnergizedHeat;
import dev.gkissel.forgeweave.block.EnergizedTankBlockEntity;
import dev.gkissel.forgeweave.block.ForgeweaveBlocks;
import dev.gkissel.forgeweave.config.ForgeweaveConfig;

/**
 * The energized tank's menu (docs/SCOPE.md M8, D-M8-11; issue #1018). The tank is a GUI block by
 * maintainer decision of 2026-09-18: the overdrive switch lives on a screen rather than on the block
 * face, which is what {@link #OVERDRIVE_BUTTON} carries.
 *
 * <p>The only slots here are the player's own inventory, which the panel art draws anyway. A tank
 * holds a fluid and a charge, so there is nothing to put an item into, and nothing can be shift
 * clicked anywhere -- see {@link #quickMoveStack}.
 *
 * <p>Where the displayed state comes from is mostly {@link SearedReservoirMenu}'s answer: not from
 * the menu. The sample, the buffer and the overdrive flag all ride {@link EnergizedTankBlockEntity}'s
 * own block-entity sync, and both sides resolve the block entity from the position this menu
 * carries.
 *
 * <p>Three things only the server knows travel as {@link ContainerData}: which formed core the tank
 * stands in, whether this tank is the one paying for the melt, and how many payments it made lately.
 * Vanilla compares a data slot every tick and sends it only when it changed, and steady work keeps the
 * count steady, so none costs a packet per tick.
 */
public class EnergizedTankMenu extends AbstractContainerMenu {
    /** The one button id this menu accepts: press overdrive. */
    public static final int OVERDRIVE_BUTTON = 0;

    /** The plain station panel this screen is drawn on, player inventory and all. */
    public static final int PANEL_WIDTH = 176;
    public static final int PANEL_HEIGHT = 177;

    private static final int INVENTORY_X = 8;
    private static final int INVENTORY_Y = 93;
    private static final int HOTBAR_Y = 151;

    /** The formed core's block, as its registry id; air's id when there is no core. */
    private static final int DATA_CORE = 0;
    private static final int DATA_HEATING = 1;
    private static final int DATA_PAYMENTS = 2;
    private static final int DATA_COUNT = 3;

    /** How far a player may stray from the tank before the screen closes; vanilla's own container reach. */
    private static final double MAX_DISTANCE_SQR = 64.0D;

    private final ContainerLevelAccess access;
    private final BlockPos tankPos;
    private final ContainerData data;

    /**
     * What the tank is doing, worst news first: {@link #of} answers with the first one that applies.
     * {@link #LOW_ENERGY} is a bar with cells lit that still cannot cover one melt tick.
     */
    public enum Status {
        DISABLED, NO_SAMPLE, NO_ENERGY, LOW_ENERGY, NOT_FORMED, OVERDRIVE, IDLE, HEATING;

        /**
         * @param cellsLit whether the energy bar shows anything, so the words never contradict it
         * @param formed   whether the tank stands in a formed multiblock
         * @param heating  whether this tank is the one paying for the melt
         */
        public static Status of(boolean active, EnergizedHeat.Source source, boolean cellsLit, boolean formed,
                boolean overdrive, boolean heating) {
            if (!active) {
                return DISABLED;
            }
            if (source.temperature() <= 0) {
                return NO_SAMPLE;
            }
            if (!source.affordable()) {
                return cellsLit ? LOW_ENERGY : NO_ENERGY;
            }
            if (!formed) {
                return NOT_FORMED;
            }
            if (overdrive) {
                return OVERDRIVE;
            }
            return heating ? HEATING : IDLE;
        }
    }

    /** Client-side: built from the open-menu packet, which carries only the tank's position. */
    public EnergizedTankMenu(int containerId, Inventory playerInventory, BlockPos tankPos) {
        this(containerId, playerInventory, ContainerLevelAccess.NULL, tankPos, new SimpleContainerData(DATA_COUNT));
    }

    /** Server-side: built by {@link EnergizedTankBlockEntity#createMenu}. */
    public EnergizedTankMenu(int containerId, Inventory playerInventory, ContainerLevelAccess access,
            BlockPos tankPos) {
        this(containerId, playerInventory, access, tankPos, new ServerData(access));
    }

    private EnergizedTankMenu(int containerId, Inventory playerInventory, ContainerLevelAccess access,
            BlockPos tankPos, ContainerData data) {
        super(ForgeweaveMenus.ENERGIZED_TANK.get(), containerId);
        this.access = access;
        this.tankPos = tankPos;
        this.data = data;
        addDataSlots(data);
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(playerInventory, col + row * 9 + 9,
                        INVENTORY_X + col * 18, INVENTORY_Y + row * 18, Slot.Section.INVENTORY));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlot(new Slot(playerInventory, col, INVENTORY_X + col * 18, HOTBAR_Y, Slot.Section.HOTBAR));
        }
    }

    /** Reads the live tank each time vanilla asks whether a value changed. */
    private record ServerData(ContainerLevelAccess access) implements ContainerData {
        @Override
        public int get(int index) {
            return access.evaluate((level, pos) -> {
                if (!(level.getBlockEntity(pos) instanceof EnergizedTankBlockEntity tank)) {
                    return 0;
                }
                return switch (index) {
                    case DATA_CORE -> BuiltInRegistries.BLOCK.getId(tank.formedCore());
                    case DATA_HEATING -> tank.heating() ? 1 : 0;
                    default -> tank.recentPayments();
                };
            }, 0);
        }

        @Override
        public void set(int index, int value) {}

        @Override
        public int getCount() {
            return DATA_COUNT;
        }
    }

    /** The tank this screen belongs to. */
    public BlockPos tankPos() {
        return tankPos;
    }

    /**
     * The tank's block entity, resolved from {@code level}: the server against its own world, the
     * screen against the client copy the block-entity sync maintains.
     */
    @Nullable
    public EnergizedTankBlockEntity tank(@Nullable Level level) {
        return level != null && level.getBlockEntity(tankPos) instanceof EnergizedTankBlockEntity tank
                ? tank
                : null;
    }

    /** The controller of the formed multiblock the tank stands in, or {@code null} when there is none. */
    @Nullable
    public Block core() {
        Block core = BuiltInRegistries.BLOCK.byId(data.get(DATA_CORE));
        return core == Blocks.AIR ? null : core;
    }

    /** Whether this tank is the one paying for the melt right now. */
    public boolean heating() {
        return data.get(DATA_HEATING) != 0;
    }

    /** How long the stored energy lasts, in seconds -- see {@link EnergizedHeat#secondsLeft}. */
    public long secondsLeft(@Nullable Level level) {
        return EnergizedHeat.secondsLeft(energy(level), costPerMeltTick(level), data.get(DATA_PAYMENTS));
    }

    /** See {@link Status}. */
    public Status status(@Nullable Level level, boolean cellsLit) {
        return Status.of(active(), new EnergizedHeat.Source(temperature(level), costPerMeltTick(level), energy(level)),
                cellsLit, core() != null, overdrive(level), heating());
    }

    /** Whether the buffer covers at least one melt tick. */
    public boolean affordable(@Nullable Level level) {
        return new EnergizedHeat.Source(temperature(level), costPerMeltTick(level), energy(level)).affordable();
    }

    /** The fuel sample, or empty when the tank holds none or is already gone. */
    public FluidStack sample(@Nullable Level level) {
        EnergizedTankBlockEntity tank = tank(level);
        return tank == null ? FluidStack.EMPTY : tank.sample().getFluid();
    }

    /** What the buffer holds right now. */
    public int energy(@Nullable Level level) {
        EnergizedTankBlockEntity tank = tank(level);
        return tank == null ? 0 : tank.buffer().getEnergyStored();
    }

    /** What the buffer holds at most, which is a live config value -- see the buffer's own javadoc. */
    public int energyCapacity(@Nullable Level level) {
        EnergizedTankBlockEntity tank = tank(level);
        return tank == null ? ForgeweaveConfig.energizedTankBuffer() : tank.buffer().getMaxEnergyStored();
    }

    /** The heat the sample gives this smeltery, on the same scale every other display shows (#933). */
    public int temperature(@Nullable Level level) {
        EnergizedTankBlockEntity tank = tank(level);
        return tank == null ? 0 : tank.temperature();
    }

    /** What one melt tick costs at the current sample and overdrive setting. */
    public int costPerMeltTick(@Nullable Level level) {
        EnergizedTankBlockEntity tank = tank(level);
        return tank == null ? 0 : tank.costPerMeltTick();
    }

    /** Whether the overdrive switch is on. */
    public boolean overdrive(@Nullable Level level) {
        EnergizedTankBlockEntity tank = tank(level);
        return tank != null && tank.overdrive();
    }

    /**
     * Whether energized tanks are switched on at all. A dormant tank still opens its screen and
     * still shows its preserved sample and buffer (D-M8-5's inert-not-destructive contract); only the
     * switch goes dead, here and on the server both.
     */
    public boolean active() {
        return ForgeweaveConfig.enabled(ForgeweaveConfig.ENERGIZED_TANK);
    }

    /** The overdrive switch, and the only mutation this menu has. */
    @Override
    public boolean clickMenuButton(Player player, int id) {
        if (id != OVERDRIVE_BUTTON || !active()) {
            return false;
        }
        access.execute((level, pos) -> {
            EnergizedTankBlockEntity tank = tank(level);
            if (tank != null) {
                tank.toggleOverdrive();
            }
        });
        return true;
    }

    /** The player's own inventory is the only inventory here, so there is nowhere to move a stack to. */
    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        return ItemStack.EMPTY;
    }

    @Override
    public boolean stillValid(Player player) {
        return access.evaluate((level, pos) -> level.getBlockState(pos).is(ForgeweaveBlocks.ENERGIZED_TANK.get())
                && player.distanceToSqr(pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D) <= MAX_DISTANCE_SQR,
                true);
    }
}
