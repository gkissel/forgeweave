package dev.gkissel.forgeweave.block;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import java.util.function.Supplier;

import javax.annotation.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.network.chat.Component;
import net.minecraft.world.Containers;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.item.ItemResource;

import dev.gkissel.forgeweave.caster.BlockSides;
import dev.gkissel.forgeweave.caster.CasterOutput;
import dev.gkissel.forgeweave.caster.OrderNetworks;
import dev.gkissel.forgeweave.caster.SideMode;
import dev.gkissel.forgeweave.compat.rs2.AutocrafterItems;
import dev.gkissel.forgeweave.compat.rs2.ForgeweaveRs2Compat;
import dev.gkissel.forgeweave.config.ForgeweaveConfig;

/**
 * What the Casters and the Caster Hub have in common (issue #986): a wall block that moves items through
 * the faces its {@link BlockSides} open, and that sleeps while there is nothing to do.
 *
 * <p>There is no ticker. The block schedules its next tick while it works, and {@link #wake} schedules one
 * when something changes. The members of one multiblock find each other through its {@link CasterCrew}.
 */
public abstract class CasterPartBlockEntity extends SmelteryIoBlockEntity implements MenuProvider {
    /** The cadence of a working Caster, the same as a melt tick. */
    public static final int WORK_INTERVAL_TICKS = SmelteryControllerBlockEntity.MELT_INTERVAL_TICKS;
    /** The cadence of a block that waits for something nobody will tell it about. */
    public static final int RECHECK_INTERVAL_TICKS = 20;

    protected static final int ASLEEP = 0;

    private static final String TAG_SIDES = "sides";

    protected final BlockSides sides;
    /** Whether the last look got anything done, which the block shows. */
    protected boolean working;
    /** Whether the last look found no standing multiblock. */
    protected boolean homeless = true;
    private long lastWorkTick = Long.MIN_VALUE / 2;
    private long lastPullTick = Long.MIN_VALUE / 2;
    /** The multiblock that last claimed this block. A new core in the old one's place knows nothing of who was waiting. */
    @Nullable
    private CasterHost claimedBy;
    /** One for each side that had an Autocrafter, because one that is asked twice in a transaction must still gather everything. */
    private final Map<Direction, AutocrafterItems> autocrafters = new EnumMap<>(Direction.class);
    /** Set while this block changes its own contents, which must not count as news. */
    private boolean busy;

    /** @param defaultFront what the front face starts as */
    protected CasterPartBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state, SideMode defaultFront) {
        super(type, pos, state);
        this.sides = new BlockSides(this, defaultFront, this::wake, this::contentsChanged);
    }

    /** One look at what there is to do. Returns the ticks until the next one, or 0 to sleep. */
    protected abstract int step();

    /** Called whenever a multiblock claims this block. */
    protected void attachedTo(CasterHost host) {}

    /** What Jade and WTHIT say about this block. */
    public abstract List<Component> overlay(HolderLookup.Provider registries);

    /** What each face lets through. */
    public BlockSides sides() {
        return sides;
    }

    public boolean isWorking() {
        return working;
    }

    protected static boolean isEnabled() {
        return ForgeweaveConfig.enabled(ForgeweaveConfig.SEARED_CASTER) && ForgeweaveConfig.enabled(ForgeweaveConfig.SMELTERY);
    }

    // ------------------------------------------------------------------ the multiblock

    /** The multiblock this block is part of, while it stands. */
    @Nullable
    protected CasterHost host() {
        BlockPos corePos = core();
        if (level == null || corePos == null || !level.isLoaded(corePos)) {
            return null;
        }
        return level.getBlockEntity(corePos) instanceof CasterHost host && host.isFormed() ? host : null;
    }

    /** Called on every scan that finds this block, so once a second on a busy smeltery. */
    @Override
    public void setCore(BlockPos corePos) {
        boolean moved = !corePos.equals(core());
        super.setCore(corePos);
        if (level == null || !(level.getBlockEntity(corePos) instanceof CasterHost host)) {
            return;
        }
        host.casterCrew().join(worldPosition);
        attachedTo(host);
        if (moved || homeless || claimedBy != host) {
            homeless = false;
            claimedBy = host;
            wake();
            host.casterCrew().wakeHubs();
        }
    }

    /** Whether the multiblock it is part of stands. */
    public boolean isInStructure() {
        return host() != null;
    }

    /** What the multiblock is called, or nothing without one. */
    public Component hostName() {
        CasterHost host = host();
        return host == null ? Component.empty() : host.casterHostName();
    }

    // ------------------------------------------------------------------ orders

    /** The Casters that can be reached through this block, from the top of the wall down. A Caster is its own only one. */
    public abstract List<CasterBlockEntity> casters();

    /** {@link #casters()} in the order they are asked to take an order. */
    protected List<CasterBlockEntity> castersInTurn() {
        return casters();
    }

    /**
     * Asks one Caster after the other to take an order whole, until one does. Everything that orders from a
     * Caster or a Hub comes through here, so there is one rule for whose turn it is.
     *
     * @param order    what each Caster is asked. True if it took the order, or would with {@code simulate}
     * @param simulate whether {@code order} only asks
     */
    public boolean offer(Predicate<CasterBlockEntity> order, boolean simulate) {
        return castersInTurn().stream().anyMatch(order);
    }

    /** Whether nothing is waiting, melting, cooling or ready to be taken. */
    public abstract boolean isDone();

    /** Hands items back to {@code network} that were taken for an order and can't be used after all. */
    protected abstract void handBack(List<ItemStack> stacks, String network);

    /** The items this block spills when it breaks. */
    protected List<ItemStack> itemsToDrop() {
        return List.of();
    }

    @Override
    public void preRemoveSideEffects(BlockPos pos, BlockState state) {
        super.preRemoveSideEffects(pos, state);
        if (level != null) {
            Containers.dropContents(level, pos, NonNullList.of(ItemStack.EMPTY, itemsToDrop().toArray(ItemStack[]::new)));
        }
    }

    // ------------------------------------------------------------------ ticking

    /** Something changed that may give this block something to do. Costs nothing while a tick is already due. */
    void wake() {
        if (level == null || level.isClientSide() || isRemoved()) {
            return;
        }
        Block block = getBlockState().getBlock();
        if (!level.getBlockTicks().hasScheduledTick(worldPosition, block)) {
            long rest = lastWorkTick + WORK_INTERVAL_TICKS - level.getGameTime();
            level.scheduleTick(worldPosition, block, (int) Math.clamp(rest, 1, WORK_INTERVAL_TICKS));
        }
    }

    /** The scheduled block tick. The tier wave shares it, so it can arrive early. */
    void scheduledTick() {
        long now = level.getGameTime();
        if (now - lastWorkTick < WORK_INTERVAL_TICKS) {
            wake();
            return;
        }
        lastWorkTick = now;
        int next = workTick();
        Block block = getBlockState().getBlock();
        if (next != ASLEEP && !level.getBlockTicks().hasScheduledTick(worldPosition, block)) {
            level.scheduleTick(worldPosition, block, next);
        }
    }

    /** One step of work. Returns the ticks until the next one, or 0 to sleep. */
    public int workTick() {
        if (level == null || level.isClientSide()) {
            return ASLEEP;
        }
        busy = true;
        working = false;
        int next;
        try {
            next = step();
        } finally {
            busy = false;
        }
        showWorking();
        return next;
    }

    /** Shows on the block whether the last look got anything done. */
    protected void showWorking() {
        BlockState state = level.getBlockState(worldPosition);
        if (state.getBlock() instanceof CasterPartBlock && state.getValue(CasterPartBlock.WORKING) != working) {
            level.setBlock(worldPosition, state.setValue(CasterPartBlock.WORKING, working), Block.UPDATE_CLIENTS);
        }
    }

    protected void contentsChanged() {
        setChanged();
        if (!busy) {
            wake();
        }
    }

    // ------------------------------------------------------------------ pulling

    /** Fetches items for {@code into} from the inventories next door, at most once a second. */
    protected void pullInto(IItemHandler into) {
        if (level.getGameTime() - lastPullTick < RECHECK_INTERVAL_TICKS) {
            return;
        }
        for (IItemHandler source : sides.pullSources()) {
            lastPullTick = level.getGameTime();
            pull(source, into);
        }
    }

    /** Moves one stack, the first that {@code into} accepts and has room for. */
    private void pull(IItemHandler source, IItemHandler into) {
        for (int slot = 0; slot < source.getSlots(); slot++) {
            ItemStack offered = source.extractItem(slot, Item.ABSOLUTE_MAX_STACK_SIZE, true);
            if (offered.isEmpty() || !into.isItemValid(0, offered)) {
                continue;
            }
            int fits = offered.getCount() - ItemHandlerHelper.insertItemStacked(into, offered, true).getCount();
            if (fits > 0) {
                ItemStack rest = ItemHandlerHelper.insertItemStacked(into, source.extractItem(slot, fits, false), false);
                if (!rest.isEmpty()) { // the source gave something other than what it promised
                    Block.popResource(level, worldPosition, rest);
                }
                return;
            }
        }
    }

    // ------------------------------------------------------------------ menu, capabilities, persistence

    /**
     * What pipes and machines at {@code side} get for items. A Refined Storage Autocrafter finds a door for its
     * orders there and not the inventory, or its items would end up under the selected cast (issue #1330).
     */
    @Nullable
    protected ResourceHandler<ItemResource> itemHandlerAt(@Nullable Direction side) {
        if (side == null) {
            return itemHandler(SideMode.IN_AND_OUT, () -> null);
        }
        Supplier<String> network = () -> OrderNetworks.at(level, worldPosition.relative(side), side.getOpposite());
        BlockPos pos = worldPosition.relative(side);
        if (level != null && level.isLoaded(pos) && ForgeweaveRs2Compat.isAutocrafter(level.getBlockState(pos))) {
            return autocrafters.computeIfAbsent(side, face -> new AutocrafterItems(this, face, () -> itemHandler(sides.mode(face), network)));
        }
        return itemHandler(sides.mode(side), network);
    }

    /** What pipes and machines at {@code side} get for leftover metal. */
    @Nullable
    protected ResourceHandler<FluidResource> fluidHandlerAt(@Nullable Direction side) {
        return side == null || sides.mode(side).gives() ? fluidHandler() : null;
    }

    /**
     * The items as a face with {@code mode} gives and takes them, or {@code null} for a closed one.
     *
     * @param network who takes from it, which decides what there is to take, see {@link CasterOutput}
     */
    @Nullable
    protected abstract ResourceHandler<ItemResource> itemHandler(SideMode mode, Supplier<String> network);

    protected abstract ResourceHandler<FluidResource> fluidHandler();

    @Override
    public Component getDisplayName() {
        return getBlockState().getBlock().getName();
    }

    /** The faces are named from the front, so a turned block answers differently on every side. */
    @Override
    @SuppressWarnings("deprecation")
    public void setBlockState(BlockState state) {
        boolean turned = state.getValue(CasterPartBlock.FACING) != getBlockState().getValue(CasterPartBlock.FACING);
        super.setBlockState(state);
        if (turned && level != null) {
            level.invalidateCapabilities(worldPosition);
            wake();
        }
    }

    @Override
    public void onLoad() {
        super.onLoad();
        wake();
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        sides.save(output.child(TAG_SIDES));
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        sides.load(input.childOrEmpty(TAG_SIDES));
    }
}
