package dev.gkissel.forgeweave.block;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import java.util.stream.IntStream;

import javax.annotation.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponentGetter;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.Containers;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.SimpleFluidContent;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.item.ItemResource;

import dev.gkissel.forgeweave.advancement.ForgeweaveCriteriaTriggers;
import dev.gkissel.forgeweave.caster.BlockSides;
import dev.gkissel.forgeweave.caster.CastRack;
import dev.gkissel.forgeweave.caster.CastTarget;
import dev.gkissel.forgeweave.caster.CasterBatch;
import dev.gkissel.forgeweave.caster.CasterInput;
import dev.gkissel.forgeweave.caster.CasterOutput;
import dev.gkissel.forgeweave.caster.CasterRecipes;
import dev.gkissel.forgeweave.caster.CasterStatus;
import dev.gkissel.forgeweave.caster.CasterView;
import dev.gkissel.forgeweave.caster.SideMode;
import dev.gkissel.forgeweave.casting.CastingRecipe;
import dev.gkissel.forgeweave.config.ForgeweaveConfig;
import dev.gkissel.forgeweave.item.ForgeweaveDataComponents;
import dev.gkissel.forgeweave.menu.SearedCasterMenu;
import dev.gkissel.forgeweave.recipe.MeltingRecipe;

/**
 * The seared Caster (issue #986): a wall block that melts items on its multiblock's heat and casts the
 * metal, or casts straight from the multiblock's tank.
 *
 * <p>One batch runs at a time and it is a single counter whatever its size, so a tick costs the same
 * for ninety items as for one. There is no ticker: the block schedules its next tick while it works
 * and sleeps when something stops it. What wakes it again:
 *
 * <ul>
 *   <li>any change to its own items, casts, leftovers or settings,
 *   <li>a change next to it, which covers redstone,
 *   <li>fuel, energy or fluid reaching the multiblock, through {@link CasterWaiters},
 *   <li>a look once a second, only while it has something to push, pulls from a neighbour, or has work
 *       and no multiblock to do it in.
 * </ul>
 *
 * <p>Which face takes items in and which gives them out is up to {@link BlockSides}.
 *
 * <p>Original Forgeweave design: Tinkers' Construct 2 has no automatic caster.
 */
public class SearedCasterBlockEntity extends SmelteryIoBlockEntity implements MenuProvider {
    /** The cadence of a working Caster, the same as a melt tick. */
    public static final int WORK_INTERVAL_TICKS = SmelteryControllerBlockEntity.MELT_INTERVAL_TICKS;
    /** The cadence of a Caster that waits for something nobody will tell it about. */
    public static final int RECHECK_INTERVAL_TICKS = 20;
    /** Leftover fluid that stops new batches: four blocks' worth. */
    public static final int LEFTOVER_LIMIT = 4 * MeltingRecipe.VALUE_BLOCK;

    private static final int ASLEEP = 0;

    private static final String TAG_RACK = "rack";
    private static final String TAG_INPUT = "input";
    private static final String TAG_OUTPUT = "output";
    private static final String TAG_LEFTOVERS = "leftovers";
    private static final String TAG_BATCH = "batch";
    private static final String TAG_POUR = "pour";
    private static final String TAG_FLUID = "fluid";
    private static final String TAG_TARGET = "target";
    private static final String TAG_PROGRESS = "progress";
    private static final String TAG_LAST_TARGET = "last_target";
    private static final String TAG_FROM_TANK = "from_tank";
    private static final String TAG_PICKED_FLUID = "picked_fluid";
    private static final String TAG_SIDES = "sides";

    private final CastRack rack = new CastRack(this::contentsChanged);
    private final CasterInput input = new CasterInput(this::contentsChanged);
    private final CasterOutput output = new CasterOutput(this::outputChanged);
    /** Bottomless, because the metal of a batch has to land somewhere. {@link #LEFTOVER_LIMIT} is what keeps it small. */
    private final SmelteryTank leftovers = new SmelteryTank(Integer.MAX_VALUE, this::contentsChanged);

    private final BlockSides sides = new BlockSides(this, SideMode.OUTPUT, this::wake, this::contentsChanged);
    private final IItemHandler defaultInput = new ItemAccess(SideMode.INPUT);
    /** One journal for every face, or an aborted transaction could put the same contents back twice. */
    private final TransferState transferState = new TransferState();
    private final Map<SideMode, ResourceHandler<ItemResource>> itemHandlers = new EnumMap<>(Map.of(
            SideMode.INPUT, TransferBridge.items(defaultInput, transferState),
            SideMode.OUTPUT, TransferBridge.items(new ItemAccess(SideMode.OUTPUT), transferState),
            SideMode.IN_AND_OUT, TransferBridge.items(new ItemAccess(SideMode.IN_AND_OUT), transferState)));
    private final ResourceHandler<FluidResource> fluidHandler = TransferBridge.fluids(new LeftoverAccess(), transferState);

    @Nullable
    private CasterBatch batch;
    @Nullable
    private Pour pour;
    /**
     * The cast the last batch asked for itself, or the default. One item can melt into more than a cycle
     * casts, and what an order leaves over that way still belongs to the order.
     */
    private CastTarget lastTarget = CastTarget.DEFAULT;
    private boolean fromTank;
    /** The tank fluid the player picked, or {@link Fluids#EMPTY} for whatever lies at the bottom. */
    private Fluid pickedFluid = Fluids.EMPTY;

    private CasterStatus status = CasterStatus.NONE;
    /** Whether the last look heated or cooled anything. */
    private boolean working;
    private long lastWorkTick = Long.MIN_VALUE / 2;
    private long lastPushTick = Long.MIN_VALUE / 2;
    private long lastPullTick = Long.MIN_VALUE / 2;
    /** Whether the last look found no standing multiblock. */
    private boolean homeless = true;
    /** The multiblock that last claimed this block. A new core in the old one's place knows nothing of who was waiting. */
    @Nullable
    private CasterHost claimedBy;
    /** Set while this block changes its own contents, which must not count as news. */
    private boolean busy;
    /** Set while a transaction that may still be undone changes the contents. The news goes out when it commits. */
    private boolean unsettled;

    /** A cast cooling without a melt: leftovers, or the multiblock's tank. The fluid stays put until it is done. */
    private static final class Pour {
        private final Fluid fluid;
        private final CastTarget target;
        private int progress;

        private Pour(Fluid fluid, CastTarget target) {
            this.fluid = fluid;
            this.target = target;
        }
    }

    public SearedCasterBlockEntity(BlockPos pos, BlockState state) {
        super(ForgeweaveBlockEntities.SEARED_CASTER.get(), pos, state);
    }

    // ------------------------------------------------------------------ what's inside

    public CastRack rack() {
        return rack;
    }

    public CasterInput input() {
        return input;
    }

    public CasterOutput output() {
        return output;
    }

    /** Fluid no cast has used yet, plus a batch's own metal while its casts wait for room. */
    public SmelteryTank leftovers() {
        return leftovers;
    }

    /** What each face lets through. */
    public BlockSides sides() {
        return sides;
    }

    /** What is melting or being cast, or {@code null}. */
    @Nullable
    public CasterBatch batch() {
        return batch;
    }

    public CasterStatus status() {
        return status;
    }

    /** Spills the items. The leftover fluid stays with the block instead. */
    @Override
    public void preRemoveSideEffects(BlockPos pos, BlockState state) {
        super.preRemoveSideEffects(pos, state);
        if (level != null) {
            Containers.dropContents(level, pos, NonNullList.of(ItemStack.EMPTY, itemsToDrop().toArray(ItemStack[]::new)));
        }
    }

    /** The items this block spills when it breaks. */
    List<ItemStack> itemsToDrop() {
        List<ItemStack> drops = new ArrayList<>();
        drops.addAll(rack.getItems());
        drops.addAll(input.getItems());
        drops.addAll(output.getItems());
        if (batch != null && !batch.isMolten()) {
            int max = batch.item().getMaxStackSize();
            for (int left = batch.count(); left > 0; left -= max) {
                drops.add(batch.item().copyWithCount(Math.min(left, max)));
            }
        }
        return drops;
    }

    private static boolean isEnabled() {
        return ForgeweaveConfig.enabled(ForgeweaveConfig.SEARED_CASTER) && ForgeweaveConfig.enabled(ForgeweaveConfig.SMELTERY);
    }

    // ------------------------------------------------------------------ the multiblock

    /** The multiblock this Caster is part of, while it stands. */
    @Nullable
    private CasterHost host() {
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
        // A reservoir has no heat and a furnace has no tank, so there the source isn't a choice.
        if (host.casterHeat() == null) {
            fromTank = true;
        } else if (host.casterTank() == null) {
            fromTank = false;
        }
        if (moved || homeless || claimedBy != host) {
            homeless = false;
            claimedBy = host;
            wake();
        }
    }

    // ------------------------------------------------------------------ orders

    /**
     * Takes every one of {@code stacks} to be cast with {@code target}, or none of them. This is the
     * door for automation that knows what it wants; hoppers and pipes come in through the item
     * capability and get the default cast.
     *
     * <p>Refuses when the cast is not on the rack, when an item melts into a fluid that cast can't
     * take, when there is no room, and when this Caster casts from the tank or is switched off.
     *
     * @param simulate answers without taking anything
     */
    public boolean accept(List<ItemStack> stacks, CastTarget target, boolean simulate) {
        List<ItemStack> wanted = stacks.stream().filter(stack -> !stack.isEmpty()).toList();
        return wanted.stream().allMatch(stack -> canTake(stack, target)) && input.insertAll(wanted, target, simulate);
    }

    /** Whether {@code stack} may enter the input at all, leaving out how much room there is. */
    public boolean canTake(ItemStack stack, CastTarget target) {
        if (level == null || level.isClientSide() || fromTank || !isEnabled()) {
            return false;
        }
        CastRack.Position position = rack.find(target);
        return position != null && recipes().canCast(stack, position);
    }

    /** Whether {@code stack} may go on the rack. */
    public boolean isCast(ItemStack stack) {
        return level != null && !level.isClientSide() && isEnabled() && recipes().isCast(stack);
    }

    private CasterRecipes recipes() {
        return CasterRecipes.of(level.registryAccess());
    }

    // ------------------------------------------------------------------ settings

    public boolean castsFromTank() {
        return fromTank;
    }

    /** Switches between the input and the tank. Items in the input and a running batch stay as they are. */
    public void setCastsFromTank(boolean fromTank) {
        CasterHost host = host();
        if (this.fromTank == fromTank
                || host != null && (fromTank ? host.casterTank() == null : host.casterHeat() == null)) {
            return;
        }
        this.fromTank = fromTank;
        pour = null;
        contentsChanged();
    }

    /** Picks which of the tank's fluids to cast. The index comes from a client. */
    public void pickTankFluid(int index) {
        CasterHost host = host();
        SmelteryTank tank = host == null ? null : host.casterTank();
        if (!fromTank || tank == null || index < 0 || index >= tank.fluids().size()) {
            return;
        }
        pickedFluid = tank.fluids().get(index).getFluid();
        pour = null;
        contentsChanged();
    }

    // ------------------------------------------------------------------ ticking

    /** Something changed that may let this Caster work. Costs nothing while a tick is already due. */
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
            next = work();
        } finally {
            busy = false;
        }
        showWorking();
        return next;
    }

    private int work() {
        if (!isEnabled()) {
            status = CasterStatus.stopped("disabled");
            giveBack(); // so the player can take everything out through the screen
            return batch != null || !input.isEmpty() ? RECHECK_INTERVAL_TICKS : ASLEEP;
        }
        push();
        pull();
        CasterHost host = host();
        homeless = host == null;
        if (host == null) {
            status = CasterStatus.stopped("no_structure");
            return batch != null || pour != null || !input.isEmpty() ? RECHECK_INTERVAL_TICKS : rest();
        }
        if (level.hasNeighborSignal(worldPosition)) {
            status = CasterStatus.waiting("redstone");
            return rest();
        }
        MeltHeat heat = host.casterHeat();
        int next = fromTank || heat == null ? castFromTank(host) : castInput(host, heat);
        setChanged();
        return next;
    }

    /** How long to sleep when blocked: for good, unless there is a neighbour to push into or to pull from. */
    private int rest() {
        boolean waits = !output.isEmpty() && !sides.pushTargets().isEmpty()
                || !fromTank && !sides.pullSources().isEmpty();
        return waits ? RECHECK_INTERVAL_TICKS : ASLEEP;
    }

    /** Like {@link #rest()}, with the multiblock asked to call when its tank changes. */
    private int restUntilTankChanges(CasterHost host) {
        host.casterWaiters().add(worldPosition);
        return rest();
    }

    // ------------------------------------------------------------------ own input

    private int castInput(CasterHost host, MeltHeat heat) {
        if (batch != null && batch.isMolten()) {
            fillCasts();
            if (batch != null) {
                status = CasterStatus.waiting("output_full");
                return rest();
            }
        }
        if (batch != null) {
            return melt(host, heat);
        }
        if (pour != null) {
            return cool(leftovers, host);
        }
        // An order is over: what it melted beyond one cycle goes into its own cast before anything else starts.
        if (lastTarget.isFixed() && input.queue().stream().noneMatch(slot -> input.target(slot).equals(lastTarget))) {
            pour = pourLeftovers(lastTarget);
            if (pour != null) {
                return cool(leftovers, host);
            }
        }
        CasterStatus blocked = startBatch(host, heat);
        if (blocked == null) {
            return melt(host, heat);
        }
        // Nothing to melt, so clear out leftovers a cast can still use. This burns no fuel.
        pour = pourLeftovers(lastTarget);
        if (pour == null) {
            pour = pourLeftovers(CastTarget.DEFAULT);
        }
        if (pour != null) {
            return cool(leftovers, host);
        }
        status = blocked;
        return rest();
    }

    @Nullable
    private Pour pourLeftovers(CastTarget target) {
        CastRack.Position position = rack.find(target);
        for (FluidStack fluid : leftovers.fluids()) {
            CastingRecipe recipe = position == null ? null : recipes().casting(position, fluid.getFluid());
            if (recipe != null && fluid.getAmount() >= recipe.amount() && output.room(recipe.result()) > 0) {
                return new Pour(fluid.getFluid(), position.target());
            }
        }
        return null;
    }

    /**
     * Moves the next stack that can run out of the input and into a batch. Returns {@code null} when
     * one started, or why none did: the first stack's reason, except that a missing cast is always
     * the more useful thing to say.
     */
    @Nullable
    private CasterStatus startBatch(CasterHost host, MeltHeat heat) {
        CasterStatus blocked = null;
        for (int slot : input.queue()) {
            CasterStatus reason = tryStart(host, heat, slot);
            if (reason == null) {
                return null;
            }
            blocked = blocked == null ? reason : blocked;
        }
        CasterStatus missing = missingCast();
        return missing != null ? missing : blocked != null ? blocked : CasterStatus.idle("idle");
    }

    @Nullable
    private CasterStatus tryStart(CasterHost host, MeltHeat heat, int slot) {
        ItemStack stack = input.getItem(slot);
        CastTarget target = input.target(slot);
        CastRack.Position position = rack.find(target);
        if (position == null) {
            return missing(target);
        }
        MeltingRecipe melting = recipes().melting(stack);
        if (melting == null || !recipes().canCast(stack, position)) {
            return CasterStatus.stopped("cannot_cast", stack.getHoverName(), name(position));
        }
        CastingRecipe casting = recipes().casting(position, melting.fluid());
        if (output.room(casting.result()) < 1) {
            return CasterStatus.waiting("output_full");
        }
        int held = amountOf(leftovers, melting.fluid());
        // A fluid still short of one cast never counts against itself, or it could never get there.
        if (leftovers.getFluidAmount() - (held < casting.amount() ? held : 0) >= LEFTOVER_LIMIT) {
            return CasterStatus.waiting("leftovers_full");
        }
        MeltHeat.Step step = heat.heatStep(neededHeat(melting));
        if (!canMelt(step)) {
            return tooCold(host, step, stack);
        }
        int size = CasterBatch.size(input.available(slot), slots(host), held,
                SmelteryControllerBlockEntity.meltAmount(melting, host.casterYield()), casting.amount());
        batch = new CasterBatch(stack, size, position.target(), target.isFixed());
        input.take(slot, size);
        return null;
    }

    private int melt(CasterHost host, MeltHeat heat) {
        MeltingRecipe melting = recipes().melting(batch.item());
        if (melting == null) {
            // Only a changed datapack gets here. The items go back, or wait until there is room.
            if (giveBack()) {
                return WORK_INTERVAL_TICKS;
            }
            status = CasterStatus.stopped("cannot_melt", batch.item().getHoverName());
            return rest();
        }
        MeltHeat.Step step = heat.heatStep(neededHeat(melting));
        if (!canMelt(step)) {
            status = tooCold(host, step, batch.item());
            return rest();
        }
        working = true;
        CasterStatus missing = missingCast();
        status = missing != null ? missing : melting(host, melting);
        batch.advance(step.progress());
        step.burn();
        if (batch.progress() >= melting.heatRequired()) {
            int perItem = SmelteryControllerBlockEntity.meltAmount(melting, host.casterYield());
            leftovers.fill(new FluidStack(melting.fluid(), perItem * batch.count()), IFluidHandler.FluidAction.EXECUTE);
            melting.byproduct().ifPresent(byproduct -> leftovers.fill(
                    new FluidStack(byproduct.fluid(), byproduct.amount() * batch.count()), IFluidHandler.FluidAction.EXECUTE));
            batch.melt(slots(host));
            lastTarget = batch.isOrder() ? batch.target() : CastTarget.DEFAULT;
            fillCasts();
            push();
        }
        return WORK_INTERVAL_TICKS;
    }

    /** Puts an unfinished batch back into the input, if all of it fits. */
    private boolean giveBack() {
        if (batch == null || batch.isMolten()) {
            return false;
        }
        List<ItemStack> items = List.of(batch.item().copyWithCount(batch.count()));
        if (!input.insertAll(items, batch.isOrder() ? batch.target() : CastTarget.DEFAULT, false)) {
            return false;
        }
        batch = null;
        return true;
    }

    /**
     * Casts a molten batch into the output, as far as there is room. Whatever its casts can't use stays
     * behind as leftovers, and so does everything if somebody took the cast away meanwhile.
     */
    private void fillCasts() {
        CastRack.Position position = rack.find(batch.target());
        MeltingRecipe melting = recipes().melting(batch.item());
        if (position == null || melting == null) {
            batch = null;
            return;
        }
        boolean stuck = pourBatch(position, melting.fluid());
        if (melting.byproduct().isPresent()) {
            stuck |= pourBatch(position, melting.byproduct().get().fluid());
        }
        if (!stuck) {
            batch = null;
        }
    }

    /** Returns whether casts are left that found no room. */
    private boolean pourBatch(CastRack.Position position, Fluid fluid) {
        CastingRecipe recipe = recipes().casting(position, fluid);
        if (recipe == null) {
            return false;
        }
        int wanted = Math.min(batch.castsLeft(), amountOf(leftovers, fluid) / recipe.amount());
        int casts = Math.min(wanted, output.room(recipe.result()));
        if (casts > 0) {
            take(leftovers, fluid, casts * recipe.amount());
            finish(recipe, casts);
            batch.poured(casts);
        }
        return casts < wanted;
    }

    private void finish(CastingRecipe recipe, int casts) {
        output.add(recipe.result(), casts);
        ForgeweaveCriteriaTriggers.CASTER_CAST.get().triggerNear(level, worldPosition);
    }

    // ------------------------------------------------------------------ casting without a melt

    private int castFromTank(CasterHost host) {
        SmelteryTank tank = host.casterTank();
        if (tank == null) {
            status = CasterStatus.stopped("no_structure");
            return rest();
        }
        Fluid fluid = tankFluid(tank);
        if (fluid == Fluids.EMPTY) {
            pour = null;
            status = CasterStatus.idle("tank_empty");
            return restUntilTankChanges(host);
        }
        if (pour != null && pour.fluid == fluid) {
            return cool(tank, host);
        }
        pour = null;
        CastRack.Position position = rack.find(CastTarget.DEFAULT);
        if (position == null) {
            status = missing(CastTarget.DEFAULT);
            return rest();
        }
        Component name = fluid.getFluidType().getDescription();
        CastingRecipe recipe = recipes().casting(position, fluid);
        if (recipe == null) {
            status = CasterStatus.stopped("cannot_cast", name, name(position));
            return restUntilTankChanges(host);
        }
        if (amountOf(tank, fluid) < recipe.amount()) {
            status = CasterStatus.waiting("tank_low", name);
            return restUntilTankChanges(host);
        }
        if (output.room(recipe.result()) < 1) {
            status = CasterStatus.waiting("output_full");
            return rest();
        }
        pour = new Pour(fluid, position.target());
        return cool(tank, host);
    }

    /** The fluid tank mode works on: the picked one while the tank has it, else none, or the bottom one if none was picked. */
    private Fluid tankFluid(SmelteryTank tank) {
        if (pickedFluid == Fluids.EMPTY) {
            return tank.getFluid().getFluid();
        }
        return amountOf(tank, pickedFluid) > 0 ? pickedFluid : Fluids.EMPTY;
    }

    /** Lets the running pour cool, then casts it. {@code tank} gives up exactly what the casts take, at the end. */
    private int cool(SmelteryTank tank, CasterHost host) {
        CastRack.Position position = rack.find(pour.target);
        CastingRecipe recipe = position == null ? null : recipes().casting(position, pour.fluid);
        if (recipe == null || amountOf(tank, pour.fluid) < recipe.amount()) {
            pour = null;
            return WORK_INTERVAL_TICKS;
        }
        int casts = Math.min(slots(host),
                Math.min(amountOf(tank, pour.fluid) / recipe.amount(), output.room(recipe.result())));
        status = CasterStatus.working(fromTank ? "from_tank" : "from_leftovers", Math.max(1, casts) * recipe.result().getCount(),
                recipe.result().getHoverName());
        int needed = recipe.cooldownTicks(pour.fluid);
        if (pour.progress < needed) {
            working = true;
            pour.progress += WORK_INTERVAL_TICKS;
            return WORK_INTERVAL_TICKS;
        }
        if (casts < 1) {
            status = CasterStatus.waiting("output_full");
            return rest();
        }
        take(tank, pour.fluid, casts * recipe.amount());
        finish(recipe, casts);
        pour = null;
        working = true;
        push();
        return WORK_INTERVAL_TICKS;
    }

    // ------------------------------------------------------------------ helpers

    /** How many casts, and how many items, one cycle may handle here. */
    private static int slots(CasterHost host) {
        return Math.clamp(host.casterSlots(), 1, ForgeweaveConfig.searedCasterMaxBatch());
    }

    private static int neededHeat(MeltingRecipe melting) {
        return melting.heatRequired() / MeltingRecipe.TIME_FACTOR;
    }

    private static boolean canMelt(MeltHeat.Step step) {
        return !step.isCold() && step.progress() > 0;
    }

    /** Why {@code step} melts nothing. Also has the multiblock call when fuel or energy arrives. */
    private CasterStatus tooCold(CasterHost host, MeltHeat.Step step, ItemStack stack) {
        host.casterWaiters().add(worldPosition);
        if (step.heat() > 0) {
            return CasterStatus.stopped("too_cold", stack.getHoverName());
        }
        String fuel = host.casterTank() == null ? "no_fuel_furnace" : host.casterFuel().electric() ? "no_fuel_energy" : "no_fuel";
        return CasterStatus.stopped(fuel);
    }

    private CasterStatus melting(CasterHost host, MeltingRecipe melting) {
        CastRack.Position position = rack.find(batch.target());
        CastingRecipe recipe = position == null ? null : recipes().casting(position, melting.fluid());
        if (recipe == null) {
            return CasterStatus.melting(batch.item().getHoverName());
        }
        long fluid = (long) SmelteryControllerBlockEntity.meltAmount(melting, host.casterYield()) * batch.count()
                + amountOf(leftovers, melting.fluid());
        int casts = (int) Math.min(slots(host), fluid / recipe.amount());
        return CasterStatus.working(batch.isOrder() ? "order" : "casting", casts * recipe.result().getCount(),
                recipe.result().getHoverName());
    }

    /** What the rack lacks for the stacks waiting on a cast of their own, or {@code null}. */
    @Nullable
    private CasterStatus missingCast() {
        for (int slot : input.queue()) {
            if (rack.find(input.target(slot)) == null) {
                return missing(input.target(slot));
            }
        }
        return null;
    }

    private static CasterStatus missing(CastTarget target) {
        return target.cast() == null ? CasterStatus.stopped("no_cast")
                : CasterStatus.stopped("missing_cast", CasterStatus.castName(target.cast()));
    }

    private static Component name(CastRack.Position position) {
        return position.index() == CastRack.BASIN ? ForgeweaveBlocks.CASTING_BASIN.get().getName()
                : position.cast().getHoverName();
    }

    private static int amountOf(SmelteryTank tank, Fluid fluid) {
        return find(tank, fluid).getAmount();
    }

    private static void take(SmelteryTank tank, Fluid fluid, int amount) {
        tank.drain(find(tank, fluid).copyWithAmount(amount), IFluidHandler.FluidAction.EXECUTE);
    }

    private static FluidStack find(SmelteryTank tank, Fluid fluid) {
        for (FluidStack held : tank.fluids()) {
            if (held.is(fluid)) {
                return held;
            }
        }
        return FluidStack.EMPTY;
    }

    // ------------------------------------------------------------------ pushing and pulling

    /** Moves finished casts into the inventories next door, at most once a second. */
    private void push() {
        if (output.isEmpty() || level.getGameTime() - lastPushTick < RECHECK_INTERVAL_TICKS) {
            return;
        }
        for (IItemHandler destination : sides.pushTargets()) {
            lastPushTick = level.getGameTime();
            output.pushInto(destination);
        }
    }

    /** Fetches items to cast with the default cast from the inventories next door, at most once a second. */
    private void pull() {
        if (fromTank || level.getGameTime() - lastPullTick < RECHECK_INTERVAL_TICKS) {
            return;
        }
        for (IItemHandler source : sides.pullSources()) {
            lastPullTick = level.getGameTime();
            pullFrom(source);
        }
    }

    /** Takes one stack, the first that can be cast and has room here. */
    private void pullFrom(IItemHandler source) {
        for (int slot = 0; slot < source.getSlots(); slot++) {
            ItemStack offered = source.extractItem(slot, Item.ABSOLUTE_MAX_STACK_SIZE, true);
            if (offered.isEmpty() || !canTake(offered, CastTarget.DEFAULT)) {
                continue;
            }
            int fits = offered.getCount() - ItemHandlerHelper.insertItemStacked(defaultInput, offered, true).getCount();
            if (fits > 0) {
                ItemStack rest = ItemHandlerHelper.insertItemStacked(defaultInput, source.extractItem(slot, fits, false), false);
                if (!rest.isEmpty()) { // the source gave something other than what it promised
                    Block.popResource(level, worldPosition, rest);
                }
                return;
            }
        }
    }

    private void showWorking() {
        BlockState state = level.getBlockState(worldPosition);
        if (state.getBlock() instanceof SearedCasterBlock && state.getValue(SearedCasterBlock.WORKING) != working) {
            level.setBlock(worldPosition, state.setValue(SearedCasterBlock.WORKING, working), Block.UPDATE_CLIENTS);
        }
    }

    private void contentsChanged() {
        if (unsettled) {
            return;
        }
        setChanged();
        if (!busy) {
            wake();
        }
    }

    private void outputChanged() {
        contentsChanged();
        if (!unsettled && level != null && !level.isClientSide()) {
            level.updateNeighbourForOutputSignal(worldPosition, getBlockState().getBlock());
        }
    }

    /** How full the output is, by vanilla's rule for containers. */
    int comparatorStrength() {
        return AbstractContainerMenu.getRedstoneSignalFromContainer(output);
    }

    // ------------------------------------------------------------------ what the screen and the overlays read

    public CasterView view() {
        CasterHost host = host();
        SmelteryTank tank = host == null ? null : host.casterTank();
        boolean showsTank = fromTank && tank != null;
        SmelteryTank shown = showsTank ? tank : leftovers;
        Fluid drawn = showsTank ? tankFluid(tank) : Fluids.EMPTY;
        int picked = drawn == Fluids.EMPTY ? -1 : IntStream.range(0, shown.fluids().size())
                .filter(index -> shown.fluids().get(index).is(drawn)).findFirst().orElse(-1);
        CasterHost.CasterFuel fuel = host == null ? CasterHost.CasterFuel.NONE : host.casterFuel();
        CastTarget active = fromTank || batch == null ? pour == null ? null : pour.target : batch.target();
        CastRack.Position position = active == null ? null : rack.find(active);
        boolean heating = !fromTank && batch != null && working;
        return new CasterView(host == null ? Component.empty() : host.casterHostName(), fromTank,
                host == null || host.casterHeat() != null, host == null || tank != null,
                shown.fluids().stream().map(FluidStack::copy).toList(), showsTank ? tank.getCapacity() : LEFTOVER_LIMIT,
                picked,
                host == null || host.casterHeat() != null, fuel.fluid().copy(), fuel.energy(), fuel.energyCapacity(),
                fuel.temperature(),
                fromTank || batch == null ? ItemStack.EMPTY : batch.item().copyWithCount(batch.count()),
                progress(), heating, position == null ? -1 : position.index(), rack.defaultPosition(),
                IntStream.range(0, CasterInput.SLOTS).mapToObj(input::target).toList(), status,
                sides.view());
    }

    private int progress() {
        if (!fromTank && batch != null) {
            MeltingRecipe melting = recipes().melting(batch.item());
            return batch.isMolten() || melting == null ? CasterView.FULL
                    : (int) Math.min(CasterView.FULL, (long) CasterView.FULL * batch.progress() / melting.heatRequired());
        }
        CastRack.Position position = pour == null ? null : rack.find(pour.target);
        CastingRecipe recipe = position == null ? null : recipes().casting(position, pour.fluid);
        return recipe == null ? 0
                : Math.min(CasterView.FULL, CasterView.FULL * pour.progress / recipe.cooldownTicks(pour.fluid));
    }

    // ------------------------------------------------------------------ menu

    @Override
    public Component getDisplayName() {
        return getBlockState().getBlock().getName();
    }

    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory playerInventory, Player player) {
        return new SearedCasterMenu(containerId, playerInventory, ContainerLevelAccess.create(level, worldPosition), this);
    }

    // ------------------------------------------------------------------ capabilities

    /**
     * Wires items and leftover fluid, face by face; called from {@code Forgeweave}'s constructor. CC:Tweaked asks
     * without a side, so that works like an In and out face whatever the six faces are set to.
     */
    public static void registerCapabilities(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(Capabilities.Item.BLOCK, ForgeweaveBlockEntities.SEARED_CASTER.get(),
                (caster, side) -> caster.itemHandlers.get(side == null ? SideMode.IN_AND_OUT : caster.sides.mode(side)));
        event.registerBlockEntity(Capabilities.Fluid.BLOCK, ForgeweaveBlockEntities.SEARED_CASTER.get(),
                (caster, side) -> side == null || caster.sides.mode(side).gives() ? caster.fluidHandler : null);
    }

    /** The faces are named from the front, so a turned block answers differently on every side. */
    @Override
    @SuppressWarnings("deprecation")
    public void setBlockState(BlockState state) {
        boolean turned = state.getValue(SearedCasterBlock.FACING) != getBlockState().getValue(SearedCasterBlock.FACING);
        super.setBlockState(state);
        if (turned && level != null) {
            level.invalidateCapabilities(worldPosition);
            wake();
        }
    }

    private record Contents(CasterInput.Snapshot input, List<ItemStack> output, List<FluidStack> leftovers) {}

    /**
     * What a transaction through the capabilities can change. Nobody hears of a change before it is certain:
     * an aborted transaction neither wakes this Caster nor updates a comparator.
     */
    private final class TransferState extends TransferBridge.State<Contents> {
        @Override
        protected Contents createSnapshot() {
            return new Contents(input.snapshot(), output.snapshot(), leftovers.snapshot());
        }

        @Override
        protected void revertToSnapshot(Contents contents) {
            change(() -> {
                input.restore(contents.input());
                output.restore(contents.output());
                leftovers.restore(contents.leftovers());
                return contents;
            });
        }

        @Override
        protected <T> T change(Supplier<T> move) {
            boolean outer = unsettled;
            unsettled = true;
            try {
                return move.get();
            } finally {
                unsettled = outer;
            }
        }

        @Override
        protected void onRootCommit(Contents original) {
            if (ItemStack.listMatches(original.output(), output.getItems())) {
                contentsChanged();
            } else {
                outputChanged();
            }
        }
    }

    /** The input, which only takes items, then the output, which only gives them. The casts stay out of reach. */
    private final class ItemAccess implements IItemHandler {
        private final int inputs;
        private final int outputs;

        private ItemAccess(SideMode mode) {
            this.inputs = mode.accepts() ? CasterInput.SLOTS : 0;
            this.outputs = mode.gives() ? CasterOutput.SLOTS : 0;
        }

        @Override
        public int getSlots() {
            return inputs + outputs;
        }

        @Override
        public ItemStack getStackInSlot(int slot) {
            return isInput(slot) ? input.getItem(slot) : output.getItem(slot - inputs);
        }

        @Override
        public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            if (!isItemValid(slot, stack) || !input.accepts(slot, stack, CastTarget.DEFAULT)) {
                return stack;
            }
            int taken = input.insert(slot, stack, CastTarget.DEFAULT, simulate);
            return taken == 0 ? stack : stack.copyWithCount(stack.getCount() - taken);
        }

        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            if (isInput(slot) || amount <= 0) {
                return ItemStack.EMPTY;
            }
            ItemStack held = output.getItem(slot - inputs);
            return simulate ? held.copyWithCount(Math.min(amount, held.getCount()))
                    : output.removeItem(slot - inputs, amount);
        }

        @Override
        public int getSlotLimit(int slot) {
            return input.getMaxStackSize();
        }

        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return isInput(slot) && canTake(stack, CastTarget.DEFAULT);
        }

        private boolean isInput(int slot) {
            return slot < inputs;
        }
    }

    /** The leftovers, for a pipe to empty. Out of sight while a batch still has casts to fill from them. */
    private final class LeftoverAccess implements IFluidHandler {
        private boolean isOpen() {
            return batch == null || !batch.isMolten();
        }

        @Override
        public int getTanks() {
            return leftovers.getTanks();
        }

        @Override
        public FluidStack getFluidInTank(int tank) {
            return isOpen() ? leftovers.getFluidInTank(tank) : FluidStack.EMPTY;
        }

        @Override
        public int getTankCapacity(int tank) {
            return LEFTOVER_LIMIT;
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
            return isOpen() ? leftovers.drain(resource, action) : FluidStack.EMPTY;
        }

        @Override
        public FluidStack drain(int maxDrain, FluidAction action) {
            return isOpen() ? leftovers.drain(maxDrain, action) : FluidStack.EMPTY;
        }
    }

    // ------------------------------------------------------------------ persistence

    @Override
    public void onLoad() {
        super.onLoad();
        wake();
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        rack.save(output.child(TAG_RACK));
        input.save(output.child(TAG_INPUT));
        this.output.save(output.child(TAG_OUTPUT));
        leftovers.serialize(output.child(TAG_LEFTOVERS));
        if (batch != null) {
            batch.save(output.child(TAG_BATCH));
        }
        if (pour != null) {
            ValueOutput saved = output.child(TAG_POUR);
            saved.putString(TAG_FLUID, BuiltInRegistries.FLUID.getKey(pour.fluid).toString());
            saved.putString(TAG_TARGET, pour.target.key());
            saved.putInt(TAG_PROGRESS, pour.progress);
        }
        output.putString(TAG_LAST_TARGET, lastTarget.key());
        output.putBoolean(TAG_FROM_TANK, fromTank);
        sides.save(output.child(TAG_SIDES));
        if (pickedFluid != Fluids.EMPTY) {
            output.putString(TAG_PICKED_FLUID, BuiltInRegistries.FLUID.getKey(pickedFluid).toString());
        }
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        rack.load(input.childOrEmpty(TAG_RACK));
        this.input.load(input.childOrEmpty(TAG_INPUT));
        output.load(input.childOrEmpty(TAG_OUTPUT));
        leftovers.deserialize(input.childOrEmpty(TAG_LEFTOVERS));
        batch = input.child(TAG_BATCH).map(CasterBatch::load).orElse(null);
        ValueInput saved = input.childOrEmpty(TAG_POUR);
        Fluid poured = fluid(saved.getStringOr(TAG_FLUID, ""));
        pour = poured == Fluids.EMPTY ? null : new Pour(poured, CastTarget.parse(saved.getStringOr(TAG_TARGET, "")));
        if (pour != null) {
            pour.progress = saved.getIntOr(TAG_PROGRESS, 0);
        }
        lastTarget = CastTarget.parse(input.getStringOr(TAG_LAST_TARGET, ""));
        fromTank = input.getBooleanOr(TAG_FROM_TANK, false);
        sides.load(input.childOrEmpty(TAG_SIDES));
        pickedFluid = fluid(input.getStringOr(TAG_PICKED_FLUID, ""));
    }

    private static Fluid fluid(String id) {
        Identifier key = id.isEmpty() ? null : Identifier.tryParse(id);
        return key == null ? Fluids.EMPTY : BuiltInRegistries.FLUID.getValue(key);
    }

    /** The leftovers ride on the dropped block. Left out when there are none, so empty Casters still stack. */
    @Override
    protected void collectImplicitComponents(DataComponentMap.Builder builder) {
        super.collectImplicitComponents(builder);
        if (!leftovers.fluids().isEmpty()) {
            builder.set(ForgeweaveDataComponents.FLUID_CONTENTS.get(),
                    leftovers.fluids().stream().map(SimpleFluidContent::copyOf).toList());
        }
    }

    @Override
    protected void applyImplicitComponents(DataComponentGetter components) {
        super.applyImplicitComponents(components);
        for (SimpleFluidContent fluid : components.getOrDefault(ForgeweaveDataComponents.FLUID_CONTENTS.get(),
                List.<SimpleFluidContent>of())) {
            leftovers.fill(fluid.copy(), IFluidHandler.FluidAction.EXECUTE);
        }
    }
}
