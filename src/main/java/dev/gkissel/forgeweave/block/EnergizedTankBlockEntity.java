package dev.gkissel.forgeweave.block;

import java.util.ArrayDeque;
import java.util.Deque;

import net.neoforged.neoforge.transfer.energy.EnergyHandler;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.TransferPreconditions;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;
import net.minecraft.core.HolderGetter;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.level.storage.ValueInput;
import javax.annotation.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;

import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.fluids.FluidStack;

import dev.gkissel.forgeweave.config.ForgeweaveConfig;
import dev.gkissel.forgeweave.menu.EnergizedTankMenu;
import dev.gkissel.forgeweave.recipe.SmelteryFuel;

/**
 * The energized tank: a smeltery wall block that heats the smeltery to the temperature of the fuel
 * it holds a sample of, and burns Forge Energy rather than the fuel to do it (docs/SCOPE.md M8,
 * D-M8-11; issue #972). Original Forgeweave design -- the 1.12 generation has no equivalent block,
 * so nothing here is derived from either clone.
 *
 * <p>It holds two things.
 *
 * <ul>
 *   <li><b>A fuel sample</b>, one bucket of a fluid that is never consumed. It says which fuel the
 *       tank is imitating, and that fluid's own {@link SmelteryFuel#temperature()} is the tank's
 *       temperature. A fluid the smeltery cannot burn is not a valid sample and the fill is refused
 *       outright rather than accepted and ignored, so a player who tries to pour water in finds out
 *       at the moment they try.
 *   <li><b>A Forge Energy buffer</b>, which is what actually burns. Mekanism, Powah or anything
 *       else exposing {@link Capabilities.Energy#BLOCK} drives it identically; there is no
 *       per-mod code anywhere in this class.
 * </ul>
 *
 * <p>The smeltery drives everything else. {@link SmelteryControllerBlockEntity} resolves which tank
 * pays and charges it once per melt tick that actually heated something -- see
 * {@link EnergizedHeat} for the two numbers involved and
 * {@link SmelteryControllerBlockEntity#meltTick()} for how the tank competes with a lit wall-tank
 * fuel. The tank has a ticker of its own only while its coil shows heat, and that one looks after
 * the coil alone ({@link EnergizedTankBlock#getTicker}).
 *
 * <p>Off under {@link ForgeweaveConfig#ENERGIZED_TANK} the block is dormant, not gone: it still
 * loads, still holds its sample, its buffer and its overdrive setting, and still accepts energy;
 * only {@link #temperature()} answers zero, which is what takes it out of the smeltery's heat
 * resolution. That is D-M8-5's inert-not-destructive contract.
 */
public class EnergizedTankBlockEntity extends BlockEntity implements StationMenuHost {
    /** One bucket, which is what "a sample" means; vanilla's own bucket volume, not a balance number. */
    public static final int SAMPLE_CAPACITY = 1000;

    /**
     * How long after a payment {@link #heating()} still answers yes. Two melt ticks, because the
     * tick that finishes an item pays nothing and a working smeltery would flicker without it.
     */
    private static final int HEATING_WINDOW_TICKS = SmelteryControllerBlockEntity.MELT_INTERVAL_TICKS * 2;

    /**
     * How long after a payment the coil still shows heat: long enough that a smeltery which waits for its next
     * item now and then does not switch it on and off. The numbers on the screens keep to {@link #heating()}.
     */
    private static final int HEAT_SHOWN_TICKS = 40;

    private static final String TAG_SAMPLE = "sample";
    private static final String TAG_ENERGY = "energy";
    private static final String TAG_OVERDRIVE = "overdrive";
    private static final String TAG_CORE = "core";

    /** Which core claimed this tank, if any -- {@link SmelteryControllerBlockEntity}'s scan sets it (#972). */
    @Nullable
    private BlockPos corePos;

    private int energy;
    private boolean overdrive;

    /**
     * The game time of each payment in the last {@link EnergizedHeat#PAYMENT_WINDOW_TICKS}, oldest first.
     * Not saved: a reloaded tank is not heating until it pays again.
     */
    private final Deque<Long> payments = new ArrayDeque<>();

    private final FluidTank sample = new FluidTank(SAMPLE_CAPACITY, this::isValidSample) {
        @Override
        protected void onContentsChanged() {
            EnergizedTankBlockEntity.this.changed();
        }
    };

    private final Buffer buffer = new Buffer();

    /** The buffer's transaction journal: what it holds, and the change hook to run when that rolls back. */
    private final EnergyState energyState = new EnergyState();

    public EnergizedTankBlockEntity(BlockPos pos, BlockState state) {
        super(ForgeweaveBlockEntities.ENERGIZED_TANK.get(), pos, state);
    }

    /** The fuel sample, filled and emptied like any other tank (a bucket, a pipe, a faucet). */
    public FluidTank sample() {
        return sample;
    }

    /** The Forge Energy buffer, which {@link Capabilities.Energy#BLOCK} hands out. */
    public Buffer buffer() {
        return buffer;
    }

    /** The energy capability (transfer API): the buffer. */
    public EnergyHandler energyHandler() {
        return buffer;
    }

    /** The fluid capability (transfer API): the sample tank. */
    public ResourceHandler<FluidResource> sampleHandler() {
        return sample;
    }

    /** Whether the overdrive button is pressed. Saved with this block entity, so it survives a reload. */
    public boolean overdrive() {
        return overdrive;
    }

    /** @see SearedTankBlockEntity#core() */
    @Nullable
    public BlockPos core() {
        return corePos;
    }

    /** @see SearedTankBlockEntity#setCore(BlockPos) */
    public void setCore(BlockPos corePos) {
        if (!corePos.equals(this.corePos)) {
            this.corePos = corePos;
            setChanged();
        }
    }

    /**
     * The controller block of the formed multiblock this tank stands in, or air when there is none.
     * {@link #core()} alone does not say: a tank keeps its claim after the core is broken or the walls
     * come down. Server-side. Asking a core for its structure rescans it at most once a second, as an
     * open smeltery screen does.
     */
    public Block formedCore() {
        if (level == null || corePos == null || !level.isLoaded(corePos)
                || !(level.getBlockEntity(corePos) instanceof TankOwner owner)) {
            return Blocks.AIR;
        }
        SmelteryStructure structure = owner.structure();
        return structure != null && structure.containsShell(worldPosition)
                ? level.getBlockState(corePos).getBlock()
                : Blocks.AIR;
    }

    /** Whether this tank is the one paying for the melt right now. Server-side, like the payment itself. */
    public boolean heating() {
        return level != null && !payments.isEmpty()
                && level.getGameTime() - payments.getLast() <= HEATING_WINDOW_TICKS;
    }

    /**
     * How many payments this tank made in the last {@link EnergizedHeat#PAYMENT_WINDOW_TICKS}, from the
     * core and every Caster together. Server-side.
     */
    public int recentPayments() {
        dropOldPayments();
        return payments.size();
    }

    private void dropOldPayments() {
        while (level != null && !payments.isEmpty()
                && level.getGameTime() - payments.getFirst() >= EnergizedHeat.PAYMENT_WINDOW_TICKS) {
            payments.removeFirst();
        }
    }

    /**
     * The temperature this tank heats its smeltery to: its fuel sample's own working heat, or
     * {@code 0} when it holds no valid sample, when it is empty, or when the toggle is off.
     */
    public int temperature() {
        if (level == null || sample.isEmpty() || !ForgeweaveConfig.enabled(ForgeweaveConfig.ENERGIZED_TANK)) {
            return 0;
        }
        return SmelteryFuel.find(level.registryAccess(), sample.getFluid().getFluid())
                .map(SmelteryFuel::temperature)
                .orElse(0);
    }

    /** What one melt tick costs this tank right now, overdrive included. */
    public int costPerMeltTick() {
        return EnergizedHeat.costPerMeltTick(temperature(),
                ForgeweaveConfig.energizedTankRfPerMeltTickBase(),
                ForgeweaveConfig.energizedTankTemperatureDivisor(),
                overdrive, ForgeweaveConfig.energizedTankOverdriveCost());
    }

    /** This tank as the smeltery's hottest-tank selection sees it -- see {@link EnergizedHeat#pick}. */
    public EnergizedHeat.Source asHeatSource() {
        return new EnergizedHeat.Source(temperature(), costPerMeltTick(), energy);
    }

    /**
     * Spends one melt tick's energy. Called by {@link SmelteryControllerBlockEntity#meltTick()} only
     * on a tick that actually heated something, and only on the one tank that won the selection --
     * so a cooler tank standing in the same wall spends nothing.
     */
    public void payMeltTick() {
        int cost = costPerMeltTick();
        if (cost <= 0 || energy < cost) {
            return;
        }
        energy -= cost;
        if (level != null) {
            payments.addLast(level.getGameTime());
            dropOldPayments();
        }
        changed();
    }

    /**
     * Presses the overdrive button, returning the new state. Mirrored onto
     * {@link EnergizedTankBlock#OVERDRIVE} so the block shows which way the button sits; this field
     * stays the authority, the block state is the view of it.
     */
    public boolean toggleOverdrive() {
        overdrive = !overdrive;
        changed();
        if (level != null && !level.isClientSide()) {
            BlockState state = getBlockState();
            if (state.hasProperty(EnergizedTankBlock.OVERDRIVE)) {
                level.setBlock(worldPosition, state.setValue(EnergizedTankBlock.OVERDRIVE, overdrive),
                        Block.UPDATE_ALL);
            }
        }
        return overdrive;
    }

    /** Whether {@code stack} is a fluid the smeltery can burn, i.e. whether it is a valid sample. */
    private boolean isValidSample(FluidStack stack) {
        if (level == null || stack.isEmpty()) {
            return false;
        }
        return SmelteryFuel.find(level.registryAccess(), stack.getFluid()).isPresent();
    }

    /**
     * Marks dirty, syncs, and wakes the smeltery whose melt may have stopped for want of heat --
     * {@link SearedTankBlockEntity}'s own arrangement for a wall tank being refilled (#97). Every
     * change a player or a cable can make routes through here, so a generator coming online restarts
     * a stalled melt without anything polling.
     */
    private void changed() {
        setChanged();
        if (level == null || level.isClientSide()) {
            return;
        }
        showLook();
        level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        if (corePos != null && level.getBlockEntity(corePos) instanceof TankOwner core) {
            core.fuelArrived();
        }
    }

    /**
     * Brings the block's look in step with the buffer and the payments. Server-side. The state is set only when
     * it differs, and without a word to the neighbours: this is a look, and nothing may react to it.
     *
     * <p>One turn glows in a tank that heats or is in overdrive, however little it holds: on a weak generator
     * the buffer never gets far from one payment. A removed tank shows nothing, since whoever still holds its
     * energy handler would put the block back.
     */
    void showLook() {
        if (level == null || level.isClientSide() || isRemoved() || !(getBlockState().getBlock() instanceof EnergizedTankBlock)) {
            return;
        }
        if (energyState.isInTransaction()) {
            return; // the energy may still be taken back, and EnergyState looks again once it is certain
        }
        BlockState state = getBlockState();
        boolean heats = !overdrive && !payments.isEmpty() && level.getGameTime() - payments.getLast() <= HEAT_SHOWN_TICKS;
        int turns = EnergizedTankBlock.turnsLit(state.getValue(EnergizedTankBlock.CHARGE), energy, ForgeweaveConfig.energizedTankBuffer());
        BlockState shown = state.setValue(EnergizedTankBlock.HEATING, heats)
                .setValue(EnergizedTankBlock.CHARGE, heats || overdrive ? Math.max(turns, 1) : turns);
        if (shown != state) {
            level.setBlock(worldPosition, shown, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        }
    }

    /** A tank from a world older than its charge states loads as an empty one, until it is looked at here. */
    @Override
    public void onLoad() {
        super.onLoad();
        showLook();
    }

    // ------------------------------------------------------------------ menu

    /**
     * The tank's own block name, so the screen's title and the block in the player's hand can never
     * disagree. There is no separate GUI-name key to keep in step with it.
     */
    @Override
    public Component getDisplayName() {
        return getBlockState().getBlock().getName();
    }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory playerInventory, Player player) {
        return new EnergizedTankMenu(containerId, playerInventory,
                ContainerLevelAccess.create(level, worldPosition), worldPosition);
    }

    @Override
    public void writeMenuData(RegistryFriendlyByteBuf buf) {
        buf.writeBlockPos(worldPosition);
    }

    // ------------------------------------------------------------------ persistence + sync

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        output.putChild(TAG_SAMPLE, sample);
        output.putInt(TAG_ENERGY, energy);
        output.putBoolean(TAG_OVERDRIVE, overdrive);
        output.storeNullable(TAG_CORE, BlockPos.CODEC, corePos);
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        sample.deserialize(input.childOrEmpty(TAG_SAMPLE));
        energy = input.getIntOr(TAG_ENERGY, 0);
        overdrive = input.getBooleanOr(TAG_OVERDRIVE, false);
        corePos = input.read(TAG_CORE, BlockPos.CODEC).orElse(null);
    }

    @Override
    public CompoundTag getUpdateTag(HolderGetter.Provider registries) {
        return saveWithoutMetadata(registries);
    }

    @Nullable
    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    /** Wires the energy and fluid capabilities; called from {@code Forgeweave}'s constructor. */
    public static void registerCapabilities(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(Capabilities.Energy.BLOCK, ForgeweaveBlockEntities.ENERGIZED_TANK.get(),
                (blockEntity, side) -> blockEntity.buffer);
        event.registerBlockEntity(Capabilities.Fluid.BLOCK, ForgeweaveBlockEntities.ENERGIZED_TANK.get(),
                (blockEntity, side) -> blockEntity.sample);
    }

    /**
     * What a transaction can change in the buffer. The block shows it only once the outermost transaction is
     * committed: a cable that merely asks, or takes its energy back, must not build a chunk section again.
     */
    private final class EnergyState extends TransferBridge.State<Integer> {
        @Override
        protected Integer createSnapshot() {
            return energy;
        }

        @Override
        protected void revertToSnapshot(Integer stored) {
            energy = stored;
            changed();
        }

        @Override
        protected void onRootCommit(Integer before) {
            showLook();
        }
    }

    /**
     * The buffer. A handful of lines rather than NeoForge's own {@code EnergyStorage}, because that
     * class fixes its capacity at construction and D-M8-8 wants every number to be a live config
     * value: this reads {@link ForgeweaveConfig#energizedTankBuffer()} on every query, so lowering
     * the option takes effect on a tank already in the ground instead of waiting for a reload.
     *
     * <p>Energy only ever leaves through {@link #payMeltTick()}. {@link Buffer#extract} takes nothing, so
     * a cable cannot pull a smeltery's heat back out into the grid that fed it.
     */
    public final class Buffer implements EnergyHandler {
        public int receiveEnergy(int toReceive, boolean simulate) {
            int accepted = Math.min(toReceive, getMaxEnergyStored() - energy);
            if (accepted <= 0) {
                return 0;
            }
            if (!simulate) {
                energy += accepted;
                changed();
            }
            return accepted;
        }

        public int getEnergyStored() {
            // A buffer filled before the option was lowered reads as full rather than over-full.
            return Math.min(energy, getMaxEnergyStored());
        }

        public int getMaxEnergyStored() {
            return ForgeweaveConfig.energizedTankBuffer();
        }

        @Override
        public long getAmountAsLong() {
            return getEnergyStored();
        }

        @Override
        public long getCapacityAsLong() {
            return getMaxEnergyStored();
        }

        @Override
        public int insert(int amount, TransactionContext transaction) {
            TransferPreconditions.checkNonNegative(amount);
            if (receiveEnergy(amount, true) <= 0) {
                return 0;
            }
            energyState.updateSnapshots(transaction);
            return receiveEnergy(amount, false);
        }

        /** Never: energy only leaves through {@link #payMeltTick()}. */
        @Override
        public int extract(int amount, TransactionContext transaction) {
            TransferPreconditions.checkNonNegative(amount);
            return 0;
        }
    }
}
