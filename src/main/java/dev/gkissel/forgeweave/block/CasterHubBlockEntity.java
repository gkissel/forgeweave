package dev.gkissel.forgeweave.block;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

import javax.annotation.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;

import dev.gkissel.forgeweave.advancement.ForgeweaveCriteriaTriggers;
import dev.gkissel.forgeweave.caster.CastRack;
import dev.gkissel.forgeweave.caster.CastTarget;
import dev.gkissel.forgeweave.caster.CasterHubView;
import dev.gkissel.forgeweave.caster.CasterOutput;
import dev.gkissel.forgeweave.caster.CasterOverlay;
import dev.gkissel.forgeweave.caster.CasterStatus;
import dev.gkissel.forgeweave.caster.SideMode;
import dev.gkissel.forgeweave.menu.CasterHubMenu;
import dev.gkissel.forgeweave.menu.CasterMenu;

/**
 * The Caster Hub (issue #986): one door for every Caster in the same multiblock. What comes in goes
 * straight into a Caster that can cast it, and what the Casters have finished comes out here.
 *
 * <p>It holds nothing. An item is either still outside or already in a Caster, so breaking or unloading
 * the Hub or a Caster at any moment can neither lose nor double one, and any number of Hubs can serve the
 * same Casters.
 *
 * <p>It only ticks while it has something to push or an inventory to pull from. The Casters wake it when
 * their output changes, see {@link CasterCrew}.
 */
public class CasterHubBlockEntity extends CasterPartBlockEntity {
    private static final String TAG_FILL_FIRST = "fill_first";

    /** Whether the first Caster with room gets everything, or else the least busy one. */
    private boolean fillFirst;
    private long lastPushTick = Long.MIN_VALUE / 2;

    private final Map<SideMode, IItemHandler> itemHandlers = new EnumMap<>(Map.of(
            SideMode.INPUT, new ItemAccess(SideMode.INPUT),
            SideMode.OUTPUT, new ItemAccess(SideMode.OUTPUT),
            SideMode.IN_AND_OUT, new ItemAccess(SideMode.IN_AND_OUT)));
    private final IFluidHandler fluidHandler = new LeftoverAccess();

    public CasterHubBlockEntity(BlockPos pos, BlockState state) {
        super(ForgeweaveBlockEntities.CASTER_HUB.get(), pos, state, SideMode.IN_AND_OUT);
    }

    /** The Casters it serves right now. One in an unloaded chunk isn't among them. */
    @Override
    public List<CasterBlockEntity> casters() {
        CasterHost host = host();
        return host == null ? List.of() : host.casterCrew().casters();
    }

    public boolean fillsFirst() {
        return fillFirst;
    }

    public void setFillsFirst(boolean fillFirst) {
        this.fillFirst = fillFirst;
        setChanged();
    }

    // ------------------------------------------------------------------ handing out work

    /** Hands {@code stack} to the Casters whose default cast takes it. Returns what none of them had room for. */
    private ItemStack handOut(ItemStack stack, boolean simulate) {
        List<CasterBlockEntity> able = new ArrayList<>(casters().stream()
                .filter(caster -> caster.canTake(stack, CastTarget.DEFAULT)).toList());
        if (!fillFirst && able.size() > 1) {
            // Between equals an Alloy Caster comes last, because the others can finish the item on their own.
            able.sort(Comparator.<CasterBlockEntity>comparingInt(caster -> caster.turnFor(stack))
                    .thenComparingInt(CasterBlockEntity::load)
                    .thenComparing(AlloyCasterBlockEntity.class::isInstance));
        }
        ItemStack rest = stack;
        for (CasterBlockEntity caster : able) {
            rest = ItemHandlerHelper.insertItemStacked(caster.itemHandler(SideMode.INPUT), rest, simulate);
            if (rest.isEmpty()) {
                break;
            }
        }
        if (!simulate && rest.getCount() < stack.getCount()) {
            handedOver();
        }
        return rest;
    }

    /**
     * Gives an order to one Caster, whole or not at all, see {@link CasterBlockEntity#accept}. AE2 and
     * Refined Storage don't name a cast, see {@code PatternOrder} and {@code IngredientOrder}. SCC's steps
     * go in through {@code CasterOrders}.
     */
    public boolean accept(List<ItemStack> stacks, CastTarget target, @Nullable ResourceLocation alloy, boolean simulate) {
        if (stacks.stream().allMatch(ItemStack::isEmpty)) {
            return false;
        }
        return offer(caster -> caster.accept(stacks, target, alloy, simulate), simulate);
    }

    /** From the top down to fill the first, or else the least busy one first and whoever stands still last. */
    @Override
    protected List<CasterBlockEntity> castersInTurn() {
        return fillFirst ? casters() : casters().stream()
                .sorted(Comparator.comparing(CasterBlockEntity::standsStill).thenComparingInt(CasterBlockEntity::load)).toList();
    }

    @Override
    public boolean offer(Predicate<CasterBlockEntity> order, boolean simulate) {
        boolean taken = super.offer(order, simulate);
        if (taken && !simulate) {
            handedOver();
        }
        return taken;
    }

    @Override
    public boolean isDone() {
        return casters().stream().allMatch(CasterBlockEntity::isDone);
    }

    /** Into the first Caster, whose output comes out here, or else onto the floor. */
    @Override
    protected void handBack(List<ItemStack> stacks) {
        casters().stream().findFirst().ifPresentOrElse(caster -> caster.handBack(stacks),
                () -> stacks.forEach(stack -> Block.popResource(level, worldPosition, stack)));
    }

    private void handedOver() {
        ForgeweaveCriteriaTriggers.CASTER_HUB_INSERT.get().triggerNear(level, worldPosition);
    }

    // ------------------------------------------------------------------ ticking

    @Override
    protected int step() {
        CasterHost host = host();
        homeless = host == null;
        List<CasterBlockEntity> casters = casters();
        boolean finished = casters.stream().anyMatch(caster -> !caster.output().isEmpty());
        if (!isEnabled()) {
            return finished ? RECHECK_INTERVAL_TICKS : ASLEEP;
        }
        if (finished) {
            push(casters);
        }
        if (!casters.isEmpty()) {
            pullInto(itemHandlers.get(SideMode.INPUT));
        }
        working = casters.stream().anyMatch(CasterPartBlockEntity::isWorking);
        boolean waits = casters.stream().anyMatch(caster -> !caster.output().isEmpty()) && !sides.pushTargets().isEmpty()
                || !casters.isEmpty() && !sides.pullSources().isEmpty();
        return waits ? RECHECK_INTERVAL_TICKS : ASLEEP;
    }

    /** Moves what the Casters have finished into the inventories next door, at most once a second. */
    private void push(List<CasterBlockEntity> casters) {
        if (level.getGameTime() - lastPushTick < RECHECK_INTERVAL_TICKS) {
            return;
        }
        for (IItemHandler destination : sides.pushTargets()) {
            lastPushTick = level.getGameTime();
            casters.forEach(caster -> caster.output().pushInto(destination));
        }
    }

    // ------------------------------------------------------------------ what the screen and the overlays read

    /** What {@code player}'s screen shows. */
    public CasterHubView view(Player player) {
        List<CasterBlockEntity> casters = casters();
        List<CasterHubView.Row> rows = casters.stream().map(caster -> new CasterHubView.Row(caster.getBlockPos(),
                caster.getBlockState(), caster.shownItem(), caster.progress(), caster.status(),
                CasterMenu.isInReach(player, caster.getBlockPos()))).toList();
        return new CasterHubView(rows, casts(casters), fillFirst, summary(casters), sides.view());
    }

    /** Every different cast on the Casters' racks, and the basin that each of them has. */
    private static List<ItemStack> casts(List<CasterBlockEntity> casters) {
        List<ItemStack> casts = new ArrayList<>();
        for (CasterBlockEntity caster : casters) {
            for (int slot = 0; slot < CastRack.CASTS; slot++) {
                ItemStack cast = caster.rack().getItem(slot);
                if (!cast.isEmpty() && casts.stream().noneMatch(other -> other.is(cast.getItem()))) {
                    casts.add(cast.copy());
                }
            }
        }
        if (!casters.isEmpty()) {
            casts.add(new ItemStack(ForgeweaveBlocks.CASTING_BASIN.get()));
        }
        return casts;
    }

    /** How many orders wait, or what is wrong with the Hub itself. */
    private CasterStatus summary(List<CasterBlockEntity> casters) {
        if (!isEnabled()) {
            return CasterStatus.stopped("disabled");
        }
        if (casters.isEmpty()) {
            return CasterStatus.stopped(host() == null ? "no_structure" : "no_casters");
        }
        int orders = ordersWaiting(casters);
        return orders == 0 ? CasterStatus.idle("no_orders") : orders == 1 ? CasterStatus.waiting("one_order")
                : CasterStatus.waiting("orders", orders);
    }

    private static int ordersWaiting(List<CasterBlockEntity> casters) {
        return casters.stream().mapToInt(CasterBlockEntity::ordersWaiting).sum();
    }

    @Override
    public List<Component> overlay(HolderLookup.Provider registries) {
        List<CasterBlockEntity> casters = casters();
        int busy = (int) casters.stream()
                .filter(caster -> caster.status().level() == CasterStatus.Level.WORKING).count();
        return CasterOverlay.hubLines(summary(casters), casters.size(), busy, ordersWaiting(casters));
    }

    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory playerInventory, Player player) {
        return new CasterHubMenu(containerId, playerInventory, ContainerLevelAccess.create(level, worldPosition), this);
    }

    // ------------------------------------------------------------------ capabilities

    /** Face by face like the Casters' own, and like an In and out face for whoever asks without a side. */
    static void registerCapabilities(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, ForgeweaveBlockEntities.CASTER_HUB.get(),
                (hub, side) -> hub.itemHandlerAt(side));
        event.registerBlockEntity(Capabilities.FluidHandler.BLOCK, ForgeweaveBlockEntities.CASTER_HUB.get(),
                (hub, side) -> hub.fluidHandlerAt(side));
    }

    @Override
    @Nullable
    protected final IItemHandler itemHandler(SideMode mode) {
        return itemHandlers.get(mode);
    }

    @Override
    protected final IFluidHandler fluidHandler() {
        return fluidHandler;
    }

    /**
     * One slot to put items in, which always looks empty because they are already in a Caster, and then
     * the output slots of every Caster in turn.
     */
    private final class ItemAccess implements IItemHandler {
        private final int inputs;
        private final boolean gives;

        private ItemAccess(SideMode mode) {
            this.inputs = mode.accepts() ? 1 : 0;
            this.gives = mode.gives();
        }

        /** The output that {@code slot} belongs to, or {@code null}. Casters come and go, so any number can come in. */
        @Nullable
        private CasterOutput output(int slot) {
            List<CasterBlockEntity> casters = casters();
            int caster = Math.floorDiv(slot - inputs, CasterOutput.SLOTS);
            return gives && caster >= 0 && caster < casters.size() ? casters.get(caster).output() : null;
        }

        @Override
        public int getSlots() {
            return inputs + (gives ? casters().size() * CasterOutput.SLOTS : 0);
        }

        @Override
        public ItemStack getStackInSlot(int slot) {
            CasterOutput output = output(slot);
            return output == null ? ItemStack.EMPTY : output.getItem((slot - inputs) % CasterOutput.SLOTS);
        }

        @Override
        public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            return slot >= inputs || stack.isEmpty() ? stack : handOut(stack, simulate);
        }

        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            CasterOutput output = output(slot);
            if (output == null || amount <= 0) {
                return ItemStack.EMPTY;
            }
            int from = (slot - inputs) % CasterOutput.SLOTS;
            ItemStack held = output.getItem(from);
            return simulate ? held.copyWithCount(Math.min(amount, held.getCount())) : output.removeItem(from, amount);
        }

        @Override
        public int getSlotLimit(int slot) {
            return Item.ABSOLUTE_MAX_STACK_SIZE;
        }

        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return slot < inputs && casters().stream().anyMatch(caster -> caster.canTake(stack, CastTarget.DEFAULT));
        }
    }

    /** The leftovers of every Caster in turn, for one pipe to empty. */
    private final class LeftoverAccess implements IFluidHandler {
        private List<IFluidHandler> handlers() {
            return casters().stream().map(CasterBlockEntity::fluidHandler).toList();
        }

        private FluidStack fluidIn(int tank) {
            for (IFluidHandler handler : handlers()) {
                if (tank < handler.getTanks()) {
                    return tank < 0 ? FluidStack.EMPTY : handler.getFluidInTank(tank);
                }
                tank -= handler.getTanks();
            }
            return FluidStack.EMPTY;
        }

        @Override
        public int getTanks() {
            return handlers().stream().mapToInt(IFluidHandler::getTanks).sum();
        }

        @Override
        public FluidStack getFluidInTank(int tank) {
            return fluidIn(tank);
        }

        @Override
        public int getTankCapacity(int tank) {
            return CasterBlockEntity.LEFTOVER_LIMIT;
        }

        @Override
        public boolean isFluidValid(int tank, FluidStack stack) {
            return false;
        }

        @Override
        public int fill(FluidStack resource, FluidAction action) {
            return 0;
        }

        @Override
        public FluidStack drain(FluidStack resource, FluidAction action) {
            int drained = 0;
            for (IFluidHandler handler : handlers()) {
                if (drained < resource.getAmount()) {
                    drained += handler.drain(resource.copyWithAmount(resource.getAmount() - drained), action).getAmount();
                }
            }
            return resource.copyWithAmount(drained);
        }

        @Override
        public FluidStack drain(int maxDrain, FluidAction action) {
            for (IFluidHandler handler : handlers()) {
                FluidStack found = handler.drain(maxDrain, FluidAction.SIMULATE);
                if (!found.isEmpty()) {
                    return drain(found.copyWithAmount(maxDrain), action);
                }
            }
            return FluidStack.EMPTY;
        }
    }

    // ------------------------------------------------------------------ persistence

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putBoolean(TAG_FILL_FIRST, fillFirst);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        fillFirst = tag.getBoolean(TAG_FILL_FIRST);
    }
}
