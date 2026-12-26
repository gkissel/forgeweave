package dev.gkissel.forgeweave.block;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import javax.annotation.Nullable;

import com.mojang.serialization.Codec;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentGetter;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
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
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.item.ItemResource;

import dev.gkissel.forgeweave.advancement.SimpleForgeweaveTrigger;
import dev.gkissel.forgeweave.caster.AlloyView;
import dev.gkissel.forgeweave.caster.BlockSides;
import dev.gkissel.forgeweave.caster.CastTarget;
import dev.gkissel.forgeweave.caster.CasterBatch;
import dev.gkissel.forgeweave.caster.CasterInput;
import dev.gkissel.forgeweave.caster.CasterOutput;
import dev.gkissel.forgeweave.caster.CasterOverlay;
import dev.gkissel.forgeweave.caster.CasterRecipes;
import dev.gkissel.forgeweave.caster.CasterStatus;
import dev.gkissel.forgeweave.caster.CasterView;
import dev.gkissel.forgeweave.caster.Promises;
import dev.gkissel.forgeweave.caster.SideMode;
import dev.gkissel.forgeweave.casting.CastingRecipe;
import dev.gkissel.forgeweave.config.ForgeweaveConfig;
import dev.gkissel.forgeweave.item.ForgeweaveDataComponents;
import dev.gkissel.forgeweave.item.ForgeweaveItems;
import dev.gkissel.forgeweave.recipe.MeltingRecipe;

/**
 * What the seared Caster and the Alloy Caster have in common (issue #986): a wall block that melts items
 * on its multiblock's heat and casts the metal, with every cast there is, its own input and output, and side settings.
 *
 * <p>One batch runs at a time and it is a single counter whatever its size, so a tick costs the same
 * for ninety items as for one. There is no ticker: the block schedules its next tick while it works
 * and sleeps when something stops it. What wakes it again:
 *
 * <ul>
 *   <li>any change to its own items, leftovers or settings,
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
public abstract class CasterBlockEntity extends CasterPartBlockEntity {
    /** Leftover fluid that stops new batches: four blocks' worth. */
    public static final int LEFTOVER_LIMIT = 4 * MeltingRecipe.VALUE_BLOCK;

    /** Below this a melt tick makes no progress, see {@link MeltHeat#heatStep}. */
    private static final int MIN_HEAT = 100;

    private static final String TAG_CAST = "cast";
    private static final String TAG_INPUT = "input";
    private static final String TAG_OUTPUT = "output";
    private static final String TAG_LEFTOVERS = "leftovers";
    private static final String TAG_BATCH = "batch";
    private static final String TAG_POUR = "pour";
    private static final String TAG_FLUID = "fluid";
    private static final String TAG_TARGET = "target";
    private static final String TAG_PROGRESS = "progress";
    private static final String TAG_LAST_TARGET = "last_target";
    private static final String TAG_RESERVED = "reserved";
    private static final String TAG_FLUIDS = "fluids";
    private static final String TAG_PROMISED = "promised";
    private static final Codec<Map<String, List<Promises.Promise>>> PROMISED_CODEC =
            Codec.unboundedMap(Codec.STRING, Promises.Promise.CODEC.listOf());
    private static final String TAG_ORDER_POUR = "order_pour";

    protected final CasterInput input = new CasterInput(this::contentsChanged);
    protected final CasterOutput output = new CasterOutput(this::outputChanged);
    /** Bottomless, because the metal of a batch has to land somewhere. {@link #LEFTOVER_LIMIT} is what keeps it small. */
    protected final SmelteryTank leftovers = new SmelteryTank(Integer.MAX_VALUE, this::contentsChanged);

    /** Where Pull puts things in. */
    private final IItemHandler itemsIn = new ItemAccess(SideMode.INPUT, () -> null);
    /** One journal for every face, or an aborted transaction could put the same contents back twice. */
    private final TransferState transferState = new TransferState();
    private final ResourceHandler<FluidResource> fluidHandler = TransferBridge.fluids(new LeftoverAccess(), transferState);

    /** The cast for whatever comes in without asking for one. Always names a cast of its own. */
    private CastTarget selected = CastTarget.of(ForgeweaveItems.CAST_INGOT.get());
    @Nullable
    protected CasterBatch batch;
    @Nullable
    protected Pour pour;
    /**
     * The cast the last batch asked for itself, or the default. One item can melt into more than a cycle
     * casts, and what an order leaves over that way still belongs to the order.
     */
    protected CastTarget lastTarget = CastTarget.DEFAULT;
    /**
     * The metal set aside for each order that isn't finished, for no one else to use. All stacks that ask
     * for the same cast and alloy are one order.
     */
    private final Map<CastTarget, List<FluidStack>> reserved = new LinkedHashMap<>();

    /** Which network waits for what, for each order that isn't finished. */
    private final Map<CastTarget, Promises> promised = new LinkedHashMap<>();

    protected CasterStatus status = CasterStatus.NONE;
    private long lastPushTick = Long.MIN_VALUE / 2;
    /** Set while a transaction that may still be undone changes the contents. The news goes out when it commits. */
    private boolean unsettled;
    private int temperature;
    private long temperatureTick = Long.MIN_VALUE / 2;
    @Nullable
    private CasterHost temperatureHost;

    /** A cast cooling without a melt: leftovers, or the multiblock's tank. The fluid stays put until it is done. */
    protected static final class Pour {
        final Fluid fluid;
        final CastTarget target;
        /** Whether it finishes an order, see {@link CasterBatch#askedFor}. */
        boolean order;
        private int progress;

        Pour(Fluid fluid, CastTarget target) {
            this.fluid = fluid;
            this.target = target;
        }

        CastTarget askedFor() {
            return order ? target : CastTarget.DEFAULT;
        }
    }

    protected CasterBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state, SideMode.OUTPUT);
    }

    // ------------------------------------------------------------------ what each Caster decides for itself

    /** One look at the work there is, with a multiblock standing and no redstone signal. Returns the ticks until the next. */
    protected abstract int work(CasterHost host);

    /** Whether this Caster uses its input at the moment. */
    protected abstract boolean takesItems();

    /** Whether {@code stack} may enter the input at all, leaving out how much room there is. */
    public abstract boolean canTake(ItemStack stack, CastTarget target);

    /** Starts a batch, or a {@link #pour}, for the stack in {@code slot}. Returns {@code null} when it did, or why not. */
    @Nullable
    protected abstract CasterStatus tryStart(CasterHost host, MeltHeat heat, int slot);

    /** The leftovers {@code target} can still use without a melt, or {@code null}. */
    @Nullable
    protected abstract Pour pourLeftovers(CasterHost host, CastTarget target);

    /**
     * Casts a molten batch into the output, as far as there is room, and sets {@link #batch} to
     * {@code null} once nothing is left to cast. Whatever its casts can't use stays behind as leftovers,
     * and so does everything if a datapack took the cast's recipe away meanwhile.
     */
    protected abstract void fillCasts();

    /** Every order for {@code stacks} that could come out as {@code result}. {@link #yieldOf} says how much of it, if any. */
    public abstract List<CastTarget> ordersMaking(ItemStack result, List<ItemStack> stacks);

    /** What this Caster would take {@code stacks} for if nobody says what they are to become. */
    public abstract CastTarget selectedOrder(List<ItemStack> stacks);

    /**
     * What {@code stacks} come out as if they are an {@code order} of their own, on the core this Caster has
     * now. Empty when that is nothing, and without a multiblock.
     */
    public abstract List<ItemStack> yieldOf(List<ItemStack> stacks, CastTarget order);

    /**
     * {@link #yieldOf} for an order this Caster could begin on right away, and empty for any other: too
     * little heat, a redstone signal, or an output with no room.
     */
    public final List<ItemStack> resultOf(List<ItemStack> stacks, CastTarget order) {
        List<ItemStack> results = yieldOf(stacks, order);
        CasterHost host = host();
        return host != null && !results.isEmpty() && results.stream().allMatch(result -> output.room(result.copyWithCount(1)) > 0)
                && isReadyFor(stacks, host, host.casterFuel().temperature()) ? results : List.of();
    }

    @Override
    public List<CasterBlockEntity> casters() {
        return List.of(this);
    }

    @Override
    public boolean isDone() {
        return input.isEmpty() && batch == null && pour == null && reserved.isEmpty() && output.isEmpty();
    }

    /** Whether {@code fluid} is a metal that {@code order} is made of, asked when a batch or a pour of it ends. */
    protected abstract boolean isMetalOf(CastTarget order, Fluid fluid);

    /** Whether {@code metal} fills another cast for {@code order}. */
    protected abstract boolean fillsACast(CastTarget order, List<FluidStack> metal);

    /** What a melting batch is going to be. */
    protected abstract CasterStatus melting(CasterHost host);

    /** The fluid the running batch is cast from. */
    protected abstract Fluid batchFluid();

    /**
     * Takes every one of {@code stacks} to be cast with {@code target}, or none of them. The door for
     * automation that knows what it wants, see each Caster's own {@code accept}.
     *
     * @param alloy    what to make of them first, or {@code null} to cast them as they melt
     * @param simulate answers without taking anything
     */
    public abstract boolean accept(List<ItemStack> stacks, CastTarget target, @Nullable Identifier alloy, boolean simulate);

    /**
     * Takes every one of {@code stacks} for {@code order}, or none of them, and keeps what they come out as
     * for {@code network}. Another one at the same Caster or Hub would otherwise get it.
     */
    public final boolean accept(List<ItemStack> stacks, CastTarget order, String network, boolean simulate) {
        List<ItemStack> results = simulate ? List.of() : yieldOf(stacks, order);
        if (!accept(stacks, order, order.alloy(), simulate)) {
            return false;
        }
        if (!results.isEmpty()) {
            Promises owed = promised.computeIfAbsent(order, key -> new Promises());
            results.forEach(result -> owed.add(network, result, result.getCount()));
        }
        return true;
    }

    /** Says that {@code count} of {@code item}, which {@code order} had no use for, go back to whoever ordered it last. */
    protected final List<Promises.Promise> forLatest(CastTarget order, ItemStack item, int count) {
        Promises owed = promised.get(order);
        return owed == null || owed.latest() == null ? List.of() : List.of(new Promises.Promise(owed.latest(), item, count));
    }

    /** Tells whoever stands near that a cast is done. */
    protected abstract SimpleForgeweaveTrigger castTrigger();

    /** Whether {@code stack} may start a slot of its own when it comes in by pipe, by Pull or by shift-click. */
    public boolean mayOpenSlot(ItemStack stack) {
        return true;
    }

    /** How much of {@code fluid} in {@code tank} may go into casts for whoever {@code askedFor} them. */
    protected int amountFor(SmelteryTank tank, Fluid fluid, CastTarget askedFor) {
        return tank == leftovers ? Math.max(0, amountOf(tank, fluid) - reservedFrom(askedFor, fluid)) : amountOf(tank, fluid);
    }

    /** Called when the {@link #pour} is over, whether or not it cast anything. */
    private void endPour() {
        reserveFor(pour.askedFor());
        pour = null;
    }

    /** Called when nothing is left to cast from the {@link #batch}. */
    protected void endBatch() {
        reserveFor(batch.askedFor());
        batch = null;
    }

    /** Whether a pipe may have {@code fluid} out of the leftovers. */
    protected boolean mayDrain(FluidStack fluid) {
        return reservedFrom(CastTarget.DEFAULT, fluid.getFluid()) == 0;
    }

    // ------------------------------------------------------------------ metal that belongs to an order

    /** How much of {@code fluid} is reserved for orders other than {@code askedFor}. */
    private int reservedFrom(CastTarget askedFor, Fluid fluid) {
        return reserved.entrySet().stream().filter(entry -> !entry.getKey().equals(askedFor))
                .flatMap(entry -> entry.getValue().stream()).filter(held -> held.is(fluid)).mapToInt(FluidStack::getAmount).sum();
    }

    /**
     * Sets aside what a batch or a pour of {@code order} left over, if the order still has casts coming.
     * Another order for the same metal would otherwise use it up and leave this one short for good.
     */
    private void reserveFor(CastTarget order) {
        List<FluidStack> before = reserved.remove(order);
        if (!order.isFixed()) {
            return;
        }
        List<FluidStack> metal = leftovers.fluids().stream()
                .filter(fluid -> isMetalOf(order, fluid.getFluid()) || before != null && before.stream().anyMatch(held -> held.is(fluid.getFluid())))
                .map(fluid -> fluid.copyWithAmount(amountFor(leftovers, fluid.getFluid(), order)))
                .filter(fluid -> !fluid.isEmpty()).toList();
        if (isWaiting(order) || isOwed(order, metal)) {
            reserved.put(order, metal);
        }
    }

    /** Whether {@code metal} still has to be cast for {@code order}. */
    private boolean isOwed(CastTarget order, List<FluidStack> metal) {
        return !metal.isEmpty() && fillsACast(order, metal);
    }

    private boolean isWaiting(CastTarget order) {
        return input.queue().stream().anyMatch(slot -> input.target(slot).equals(order));
    }

    private void releaseFinishedOrders() {
        reserved.entrySet().removeIf(entry -> !isWaiting(entry.getKey())
                && (batch == null || !batch.askedFor().equals(entry.getKey()))
                && (pour == null || !pour.askedFor().equals(entry.getKey()))
                && !isOwed(entry.getKey(), entry.getValue()));
        promised.keySet().removeIf(order -> !isWaiting(order) && !reserved.containsKey(order)
                && (batch == null || !batch.askedFor().equals(order)) && (pour == null || !pour.askedFor().equals(order)));
    }

    /**
     * Whether an order for {@code stacks} could begin melting now, leaving out how much room there is. Lights
     * nothing, and is cheap enough to ask every tick: the heat it goes by is up to one melt tick old.
     */
    public final boolean isReadyFor(List<ItemStack> stacks) {
        CasterHost host = host();
        return host != null && isReadyFor(stacks, host, temperatureOf(host));
    }

    private boolean isReadyFor(List<ItemStack> stacks, CasterHost host, int temperature) {
        int heat = temperature - MeltingRecipe.AMBIENT_TEMPERATURE;
        return host.casterHeat() != null && heat >= MIN_HEAT && !level.hasNeighborSignal(worldPosition)
                && stacks.stream().map(recipes()::melting).allMatch(melting -> melting != null && heat >= neededHeat(melting));
    }

    /** Asking the multiblock can send its fuel gauge to every client nearby, which is too much for every tick. */
    private int temperatureOf(CasterHost host) {
        long now = level.getGameTime();
        if (now < temperatureTick || now - temperatureTick >= WORK_INTERVAL_TICKS || temperatureHost != host) {
            temperatureTick = now;
            temperatureHost = host;
            temperature = host.casterFuel().temperature();
        }
        return temperature;
    }

    // ------------------------------------------------------------------ orders

    /** Whether an order that comes in now would be worked on: switched on, melting items, in a standing multiblock with heat. */
    public boolean takesOrders() {
        if (level == null || level.isClientSide() || !isEnabled() || !takesItems()) {
            return false;
        }
        CasterHost host = host();
        return host != null && host.casterHeat() != null;
    }

    /** What an ore's metal is multiplied by here, or 0 without a multiblock. */
    public float oreYield() {
        CasterHost host = host();
        return host == null ? 0 : host.casterYield();
    }

    /** The items that are melting, and those that have melted and wait for room to be cast. */
    public List<ItemStack> itemsInWork() {
        return batch == null ? List.of()
                : batch.parts().stream().map(part -> part.item().copyWithCount(part.count())).toList();
    }

    /** Whether there is metal to cast that no batch accounts for: in a cast already, or still to go into one. */
    public boolean isPouring() {
        CasterHost host = pour == null ? host() : null;
        return pour != null || host != null && pourLeftovers(host, lastTarget) != null;
    }

    /** Into the output if they fit, or else onto the floor. */
    @Override
    protected void handBack(List<ItemStack> stacks, String network) {
        for (ItemStack stack : stacks) {
            int fits = Math.min(stack.getCount(), output.room(stack.copyWithCount(1)));
            if (fits > 0) {
                output.add(stack.copyWithCount(1), fits, List.of(new Promises.Promise(network, stack.copyWithCount(1), fits)));
            }
            if (fits < stack.getCount()) {
                Block.popResource(level, worldPosition, stack.copyWithCount(stack.getCount() - fits));
            }
        }
    }

    // ------------------------------------------------------------------ what's inside

    /** Every cast this Caster has, which is every cast there is, in the order its screen shows them. */
    public List<CastTarget> casts() {
        return recipes().casts();
    }

    /** Whether this Caster has the cast {@code target} asks for. It always has a selected one. */
    public boolean hasCast(CastTarget target) {
        return recipes().hasCast(castFor(target));
    }

    /** The cast for items that don't ask for one. The first in the list stands in while no recipe uses the player's. */
    public CastTarget selectedCast() {
        return recipes().hasCast(selected) ? selected : casts().getFirst();
    }

    /** Selects one of {@link #casts}. Returns whether {@code cast} is one, since it may come from a client. */
    public boolean selectCast(CastTarget cast) {
        if (!recipes().hasCast(cast)) {
            return false;
        }
        selected = cast;
        contentsChanged();
        return true;
    }

    /** The cast {@code target} is cast in: its own, or the selected one. */
    protected CastTarget castFor(CastTarget target) {
        return target.isFixed() ? target.withAlloy(null) : selectedCast();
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

    /** What is melting or being cast, or {@code null}. */
    @Nullable
    public CasterBatch batch() {
        return batch;
    }

    public CasterStatus status() {
        return status;
    }

    @Override
    public void preRemoveSideEffects(BlockPos pos, BlockState state) {
        super.preRemoveSideEffects(pos, state);
        tellHubs();
    }

    /** The items this block spills when it breaks. The leftover fluid stays with the block instead. */
    @Override
    protected List<ItemStack> itemsToDrop() {
        List<ItemStack> drops = new ArrayList<>();
        drops.addAll(input.getItems());
        drops.addAll(output.getItems());
        if (batch != null && !batch.isMolten()) {
            for (CasterBatch.Part part : batch.parts()) {
                int max = part.item().getMaxStackSize();
                for (int left = part.count(); left > 0; left -= max) {
                    drops.add(part.item().copyWithCount(Math.min(left, max)));
                }
            }
        }
        return drops;
    }

    protected CasterRecipes recipes() {
        return CasterRecipes.of(level.registryAccess());
    }

    // ------------------------------------------------------------------ ticking

    @Override
    protected int step() {
        if (!isEnabled()) {
            status = CasterStatus.stopped("disabled");
            giveBack(); // so the player can take everything out through the screen
            return batch != null || !input.isEmpty() ? RECHECK_INTERVAL_TICKS : ASLEEP;
        }
        push();
        if (takesItems()) {
            pullInto(itemsIn);
        }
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
        int next = work(host);
        setChanged();
        return next;
    }

    /** How long to sleep when blocked: for good, unless there is a neighbour to push into or to pull from. */
    protected int rest() {
        boolean waits = !output.isEmpty() && !sides.pushTargets().isEmpty()
                || takesItems() && !sides.pullSources().isEmpty();
        return waits ? RECHECK_INTERVAL_TICKS : ASLEEP;
    }

    // ------------------------------------------------------------------ own input

    protected int castInput(CasterHost host, MeltHeat heat) {
        releaseFinishedOrders();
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
        for (CastTarget order : Stream.concat(Stream.of(lastTarget), List.copyOf(reserved.keySet()).stream()).distinct().toList()) {
            pour = order.isFixed() && !isWaiting(order) ? pourLeftovers(host, order) : null;
            if (pour != null) {
                return cool(leftovers, host);
            }
        }
        CasterStatus blocked = startBatch(host, heat);
        if (blocked == null) {
            return pour != null ? cool(leftovers, host) : melt(host, heat);
        }
        // Nothing to melt, so clear out leftovers a cast can still use. This burns no fuel.
        pour = pourLeftovers(host, lastTarget);
        if (pour == null) {
            pour = pourLeftovers(host, CastTarget.DEFAULT);
        }
        if (pour != null) {
            return cool(leftovers, host);
        }
        status = blocked;
        return rest();
    }

    /**
     * Moves the next stack that can run out of the input and into a batch. Returns {@code null} when
     * one started, or why none did, which is the first stack's reason.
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
        return blocked != null ? blocked : CasterStatus.idle("idle");
    }

    private int melt(CasterHost host, MeltHeat heat) {
        List<MeltingRecipe> meltings = new ArrayList<>();
        MeltingRecipe slowest = null;
        ItemStack slowestItem = ItemStack.EMPTY;
        for (CasterBatch.Part part : batch.parts()) {
            MeltingRecipe melting = recipes().melting(part.item());
            if (melting == null) {
                // Only a changed datapack gets here. The items go back, or wait until there is room.
                if (giveBack()) {
                    return WORK_INTERVAL_TICKS;
                }
                status = CasterStatus.stopped("cannot_melt", part.item().getHoverName());
                return rest();
            }
            meltings.add(melting);
            if (slowest == null || melting.heatRequired() > slowest.heatRequired()) {
                slowest = melting;
                slowestItem = part.item();
            }
        }
        MeltHeat.Step step = heat.heatStep(neededHeat(slowest));
        if (!canMelt(step)) {
            status = tooCold(host, step, slowestItem);
            return rest();
        }
        working = true;
        status = melting(host);
        batch.advance(step.progress());
        step.burn();
        if (batch.progress() >= slowest.heatRequired()) {
            for (int index = 0; index < meltings.size(); index++) {
                collect(meltings.get(index), batch.parts().get(index).count(), host);
            }
            batch.melt(slots(host));
            lastTarget = batch.askedFor();
            fillCasts();
            push();
        }
        return WORK_INTERVAL_TICKS;
    }

    /** Pours what {@code count} items melted into where the leftovers are. */
    private void collect(MeltingRecipe melting, int count, CasterHost host) {
        int perItem = SmelteryControllerBlockEntity.meltAmount(melting, host.casterYield());
        leftovers.fill(new FluidStack(melting.fluid(), perItem * count), IFluidHandler.FluidAction.EXECUTE);
        melting.byproduct().ifPresent(byproduct -> leftovers.fill(
                new FluidStack(byproduct.fluid(), byproduct.amount() * count), IFluidHandler.FluidAction.EXECUTE));
    }

    /** Puts an unfinished batch back into the input, if all of it fits. */
    private boolean giveBack() {
        if (batch == null || batch.isMolten()) {
            return false;
        }
        List<ItemStack> items = batch.parts().stream().map(part -> part.item().copyWithCount(part.count())).toList();
        if (!input.insertAll(items, batch.askedFor(), false)) {
            return false;
        }
        batch = null;
        return true;
    }

    /** Returns whether casts are left that found no room. */
    protected boolean pourBatch(Fluid fluid) {
        CastingRecipe recipe = recipes().casting(castFor(batch.target()), fluid);
        if (recipe == null) {
            return false;
        }
        int wanted = Math.min(batch.castsLeft(), amountFor(leftovers, fluid, batch.askedFor()) / recipe.amount());
        int casts = Math.min(wanted, output.room(recipe.result()));
        if (casts > 0) {
            take(leftovers, fluid, casts * recipe.amount());
            finish(recipe, casts, batch.askedFor());
            batch.poured(casts);
        }
        return casts < wanted;
    }

    private void finish(CastingRecipe recipe, int casts, CastTarget askedFor) {
        Promises owed = promised.get(askedFor);
        output.add(recipe.result(), casts, owed == null ? List.of() : owed.take(recipe.result(), casts * recipe.result().getCount(), null));
        castTrigger().triggerNear(level, worldPosition);
    }

    /** Lets the running pour cool, then casts it. {@code tank} gives up exactly what the casts take, at the end. */
    protected int cool(SmelteryTank tank, CasterHost host) {
        CastingRecipe recipe = recipes().casting(castFor(pour.target), pour.fluid);
        if (recipe == null || amountFor(tank, pour.fluid, pour.askedFor()) < recipe.amount()) {
            endPour();
            return WORK_INTERVAL_TICKS;
        }
        int casts = Math.min(slots(host),
                Math.min(amountFor(tank, pour.fluid, pour.askedFor()) / recipe.amount(), output.room(recipe.result())));
        status = CasterStatus.working(tank == leftovers ? "from_leftovers" : "from_tank", Math.max(1, casts) * recipe.result().getCount(),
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
        finish(recipe, casts, pour.askedFor());
        endPour();
        working = true;
        push();
        return WORK_INTERVAL_TICKS;
    }

    // ------------------------------------------------------------------ helpers

    /** How many casts, and how many items, one cycle may handle here. */
    protected static int slots(CasterHost host) {
        return Math.clamp(host.casterSlots(), 1, ForgeweaveConfig.searedCasterMaxBatch());
    }

    protected static int neededHeat(MeltingRecipe melting) {
        return melting.heatRequired() / MeltingRecipe.TIME_FACTOR;
    }

    protected static boolean canMelt(MeltHeat.Step step) {
        return !step.isCold() && step.progress() > 0;
    }

    /** Why {@code step} melts nothing. Also has the multiblock call when fuel or energy arrives. */
    protected CasterStatus tooCold(CasterHost host, MeltHeat.Step step, ItemStack stack) {
        host.casterWaiters().add(worldPosition);
        if (step.heat() > 0) {
            return CasterStatus.stopped("too_cold", stack.getHoverName());
        }
        String fuel = host.casterTank() == null ? "no_fuel_furnace" : host.casterFuel().electric() ? "no_fuel_energy" : "no_fuel";
        return CasterStatus.stopped(fuel);
    }

    /** For an order whose cast no recipe uses any more. */
    protected static CasterStatus unusedCast(CastTarget cast) {
        return CasterStatus.stopped("unused_cast", cast.name());
    }

    protected static int amountOf(SmelteryTank tank, Fluid fluid) {
        return find(tank, fluid).getAmount();
    }

    protected static void take(SmelteryTank tank, Fluid fluid, int amount) {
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

    // ------------------------------------------------------------------ pushing

    /** Moves finished casts into the inventories next door, at most once a second. */
    private void push() {
        if (output.isEmpty() || level.getGameTime() - lastPushTick < RECHECK_INTERVAL_TICKS) {
            return;
        }
        for (BlockSides.Neighbour destination : sides.pushTargets()) {
            lastPushTick = level.getGameTime();
            output.pushInto(destination.items(), destination.network());
        }
    }

    @Override
    protected void contentsChanged() {
        if (!unsettled) {
            super.contentsChanged();
        }
    }

    @Override
    protected void showWorking() {
        boolean shown = getBlockState().getValue(CasterBlock.WORKING);
        super.showWorking();
        if (shown != working) {
            tellHubs();
        }
    }

    private void outputChanged() {
        contentsChanged();
        if (!unsettled && level != null && !level.isClientSide()) {
            level.updateNeighbourForOutputSignal(worldPosition, getBlockState().getBlock());
            tellHubs();
        }
    }

    /** Lets the multiblock's Hubs know there may be something new here for them. */
    void tellHubs() {
        BlockPos corePos = core();
        if (level != null && !level.isClientSide() && corePos != null && level.isLoaded(corePos)
                && level.getBlockEntity(corePos) instanceof CasterHost host) {
            host.casterCrew().wakeHubs();
        }
    }

    /** How full the output is, by vanilla's rule for containers. */
    int comparatorStrength() {
        return AbstractContainerMenu.getRedstoneSignalFromContainer(output);
    }

    // ------------------------------------------------------------------ what a Hub asks

    /**
     * How much {@code stack} should come here when a Hub shares work evenly: 0 if this Caster waits for
     * just that, 1 if it can use it, 2 if it stands still and any other should have it first.
     */
    int turnFor(ItemStack stack) {
        return standsStill() ? 2 : 1;
    }

    /** Whether something stops this Caster that more items won't help with. */
    boolean standsStill() {
        return !working && (status.level() == CasterStatus.Level.WAITING || status.level() == CasterStatus.Level.STOPPED);
    }

    /** The items inside that are still to be melted. */
    int load() {
        int items = batch == null || batch.isMolten() ? 0 : batch.count();
        return items + input.getItems().stream().mapToInt(ItemStack::getCount).sum();
    }

    /** The orders that wait in the input. Stacks for the same cast and alloy count as one. */
    int ordersWaiting() {
        return (int) input.queue().stream().map(input::target).filter(CastTarget::isFixed).distinct().count();
    }

    /** What is being cast, or else the cast it is for. The basin block stands for the basin. */
    ItemStack shownItem() {
        CastTarget active = activeTarget();
        CastTarget cast = castFor(active == null ? CastTarget.DEFAULT : active);
        if (active != null && status.level() == CasterStatus.Level.WORKING) {
            CastingRecipe recipe = recipes().casting(cast, takesItems() && batch != null ? batchFluid() : pour.fluid);
            if (recipe != null) {
                return recipe.result().copyWithCount(1);
            }
        }
        return cast.icon();
    }

    /** The cast at work, or {@code null}. */
    @Nullable
    private CastTarget activeTarget() {
        return takesItems() && batch != null ? batch.target() : pour == null ? null : pour.target;
    }

    // ------------------------------------------------------------------ what the screen and the overlays read

    public abstract CasterView view();

    @Override
    public List<Component> overlay(HolderLookup.Provider registries) {
        return CasterOverlay.lines(view(), registries);
    }

    /** The view with everything both Casters show the same way filled in. */
    protected CasterView view(@Nullable CasterHost host, List<FluidStack> fluids, int capacity, int picked, AlloyView alloy) {
        boolean noHost = host == null;
        CasterHost.CasterFuel fuel = noHost ? CasterHost.CasterFuel.NONE : host.casterFuel();
        boolean melts = takesItems() && batch != null;
        CastTarget active = activeTarget();
        return new CasterView(hostName(), !takesItems(),
                noHost || host.casterHeat() != null, noHost || host.casterTank() != null,
                fluids.stream().map(FluidStack::copy).toList(), capacity, picked,
                noHost || host.casterHeat() != null, fuel.fluid().copy(), fuel.energy(), fuel.energyCapacity(),
                fuel.temperature(),
                melts ? batch.item().copyWithCount(batch.count()) : ItemStack.EMPTY,
                progress(), melts && working, active == null ? CastTarget.DEFAULT : castFor(active), selectedCast(),
                IntStream.range(0, CasterInput.SLOTS).mapToObj(input::target).toList(), status,
                sides.view(), alloy);
    }

    /** How far the batch or the pour is, from 0 to {@link CasterView#FULL}. */
    protected int progress() {
        if (takesItems() && batch != null) {
            int required = 0;
            for (CasterBatch.Part part : batch.parts()) {
                MeltingRecipe melting = recipes().melting(part.item());
                if (melting == null) {
                    return CasterView.FULL;
                }
                required = Math.max(required, melting.heatRequired());
            }
            return batch.isMolten() ? CasterView.FULL
                    : (int) Math.min(CasterView.FULL, (long) CasterView.FULL * batch.progress() / Math.max(1, required));
        }
        CastingRecipe recipe = pour == null ? null : recipes().casting(castFor(pour.target), pour.fluid);
        return recipe == null ? 0
                : Math.min(CasterView.FULL, CasterView.FULL * pour.progress / recipe.cooldownTicks(pour.fluid));
    }

    // ------------------------------------------------------------------ capabilities

    /**
     * Wires items and leftover fluid, face by face; called from {@code Forgeweave}'s constructor. CC:Tweaked asks
     * without a side, so that works like an In and out face whatever the six faces are set to.
     */
    public static void registerCapabilities(RegisterCapabilitiesEvent event) {
        registerCapabilities(event, ForgeweaveBlockEntities.SEARED_CASTER.get());
        registerCapabilities(event, ForgeweaveBlockEntities.ALLOY_CASTER.get());
        CasterHubBlockEntity.registerCapabilities(event);
    }

    private static <T extends CasterBlockEntity> void registerCapabilities(RegisterCapabilitiesEvent event, BlockEntityType<T> type) {
        event.registerBlockEntity(Capabilities.Item.BLOCK, type, (caster, side) -> caster.itemHandlerAt(side));
        event.registerBlockEntity(Capabilities.Fluid.BLOCK, type, (caster, side) -> caster.fluidHandlerAt(side));
    }

    @Override
    @Nullable
    protected final ResourceHandler<ItemResource> itemHandler(SideMode mode, Supplier<String> network) {
        return mode == SideMode.OFF ? null : TransferBridge.items(new ItemAccess(mode, network), transferState);
    }

    @Override
    protected final ResourceHandler<FluidResource> fluidHandler() {
        return fluidHandler;
    }

    private record Contents(CasterInput.Snapshot input, CasterOutput.Snapshot output, List<FluidStack> leftovers,
            Map<CastTarget, List<FluidStack>> reserved) {}

    /**
     * What a transaction through the capabilities can change. Nobody hears of a change before it is certain:
     * an aborted transaction neither wakes this Caster nor updates a comparator.
     */
    private final class TransferState extends TransferBridge.State<Contents> {
        @Override
        protected Contents createSnapshot() {
            return new Contents(input.snapshot(), output.snapshot(), leftovers.snapshot(), new LinkedHashMap<>(reserved));
        }

        @Override
        protected void revertToSnapshot(Contents contents) {
            change(() -> {
                input.restore(contents.input());
                output.restore(contents.output());
                leftovers.restore(contents.leftovers());
                reserved.clear();
                reserved.putAll(contents.reserved());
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
            if (ItemStack.listMatches(original.output().items(), output.getItems())) {
                contentsChanged();
            } else {
                outputChanged();
            }
        }
    }

    /** The input, which only takes items, then the output, which only gives them. */
    private final class ItemAccess implements IItemHandler {
        private final int inputs;
        private final int outputs;
        private final Supplier<String> network;

        private ItemAccess(SideMode mode, Supplier<String> network) {
            this.inputs = mode.accepts() ? CasterInput.SLOTS : 0;
            this.outputs = mode.gives() ? CasterOutput.SLOTS : 0;
            this.network = network;
        }

        @Override
        public int getSlots() {
            return inputs + outputs;
        }

        @Override
        public ItemStack getStackInSlot(int slot) {
            return isInput(slot) ? input.getItem(slot) : output.visible(slot - inputs, output.networkOf(network));
        }

        @Override
        public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            if (!isItemValid(slot, stack) || !input.accepts(slot, stack, CastTarget.DEFAULT)
                    || input.getItem(slot).isEmpty() && !mayOpenSlot(stack)) {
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
            return output.take(slot - inputs, amount, output.networkOf(network), simulate);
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
        private boolean isOpen(FluidStack fluid) {
            return (batch == null || !batch.isMolten()) && mayDrain(fluid);
        }

        @Override
        public int getTanks() {
            return leftovers.getTanks();
        }

        @Override
        public FluidStack getFluidInTank(int tank) {
            FluidStack fluid = leftovers.getFluidInTank(tank);
            return isOpen(fluid) ? fluid : FluidStack.EMPTY;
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
            return isOpen(resource) ? leftovers.drain(resource, action) : FluidStack.EMPTY;
        }

        @Override
        public FluidStack drain(int maxDrain, FluidAction action) {
            for (FluidStack fluid : leftovers.fluids()) {
                if (isOpen(fluid)) {
                    return leftovers.drain(fluid.copyWithAmount(maxDrain), action);
                }
            }
            return FluidStack.EMPTY;
        }
    }

    // ------------------------------------------------------------------ persistence

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        output.putString(TAG_CAST, selected.key());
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
            output.putBoolean(TAG_ORDER_POUR, pour.order);
        }
        output.putString(TAG_LAST_TARGET, lastTarget.key());
        if (!reserved.isEmpty()) {
            ValueOutput.ValueOutputList orders = output.childrenList(TAG_RESERVED);
            reserved.forEach((order, fluids) -> {
                ValueOutput entry = orders.addChild();
                entry.putString(TAG_TARGET, order.key());
                ValueOutput.TypedOutputList<FluidStack> held = entry.list(TAG_FLUIDS, FluidStack.CODEC);
                fluids.forEach(held::add);
            });
        }
        if (!promised.isEmpty()) {
            Map<String, List<Promises.Promise>> owed = new LinkedHashMap<>();
            promised.forEach((order, promises) -> owed.put(order.key(), promises.all()));
            output.store(TAG_PROMISED, PROMISED_CODEC, owed);
        }
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        // A cast whose mod is gone reads back as no cast at all, and so does a tag from an item with none.
        CastTarget cast = CastTarget.parse(input.getStringOr(TAG_CAST, ""));
        selected = cast.isFixed() ? cast : CastTarget.of(ForgeweaveItems.CAST_INGOT.get());
        this.input.load(input.childOrEmpty(TAG_INPUT));
        output.load(input.childOrEmpty(TAG_OUTPUT));
        leftovers.deserialize(input.childOrEmpty(TAG_LEFTOVERS));
        batch = input.child(TAG_BATCH).map(CasterBatch::load).orElse(null);
        ValueInput saved = input.childOrEmpty(TAG_POUR);
        Fluid poured = fluid(saved.getStringOr(TAG_FLUID, ""));
        pour = poured == Fluids.EMPTY ? null : new Pour(poured, CastTarget.parse(saved.getStringOr(TAG_TARGET, "")));
        if (pour != null) {
            pour.progress = saved.getIntOr(TAG_PROGRESS, 0);
            pour.order = input.getBooleanOr(TAG_ORDER_POUR, false);
        }
        reserved.clear();
        for (ValueInput order : input.childrenListOrEmpty(TAG_RESERVED)) {
            reserved.put(CastTarget.parse(order.getStringOr(TAG_TARGET, "")),
                    order.listOrEmpty(TAG_FLUIDS, FluidStack.CODEC).stream().toList());
        }
        promised.clear();
        input.read(TAG_PROMISED, PROMISED_CODEC).orElse(Map.of()).forEach((order, owed) -> {
            Promises promises = new Promises();
            promises.restore(owed);
            promised.put(CastTarget.parse(order), promises);
        });
        lastTarget = CastTarget.parse(input.getStringOr(TAG_LAST_TARGET, ""));
    }

    protected static Fluid fluid(String id) {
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
