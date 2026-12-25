package dev.gkissel.forgeweave.block;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.IntStream;

import javax.annotation.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;

import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

import dev.gkissel.forgeweave.advancement.ForgeweaveCriteriaTriggers;
import dev.gkissel.forgeweave.advancement.SimpleForgeweaveTrigger;
import dev.gkissel.forgeweave.caster.Alloy;
import dev.gkissel.forgeweave.caster.AlloyLook;
import dev.gkissel.forgeweave.caster.AlloyPlan;
import dev.gkissel.forgeweave.caster.AlloyView;
import dev.gkissel.forgeweave.caster.CastRack;
import dev.gkissel.forgeweave.caster.CastTarget;
import dev.gkissel.forgeweave.caster.CasterBatch;
import dev.gkissel.forgeweave.caster.CasterInput;
import dev.gkissel.forgeweave.caster.CasterStatus;
import dev.gkissel.forgeweave.caster.CasterView;
import dev.gkissel.forgeweave.casting.CastingRecipe;
import dev.gkissel.forgeweave.menu.AlloyCasterMenu;
import dev.gkissel.forgeweave.recipe.MeltingRecipe;

/**
 * The Alloy Caster (issue #986): a {@link CasterBlockEntity} that melts the metals of one alloy, mixes
 * them and casts the alloy. The player picks the alloy, and an order names its own.
 *
 * <p>Its three tanks are the fluids of the alloy at hand. They and everything else live in the one
 * {@link #leftovers() store} every Caster has, so changing to another alloy moves nothing: what the new
 * one uses shows up in its tanks, and what it doesn't use is the side buffer that a pipe can empty.
 * Fluid of one alloy is in no other alloy's way until that buffer is full, and then the Caster says so.
 *
 * <p>It mixes only as much as the casts of a batch take, so metal waits unmixed and stays good for any
 * alloy that uses it. The exception is an order too big for one batch: what it has melted so far is
 * {@link #reserved} until the rest is in, or another alloy could use it up and leave the order short.
 */
public class AlloyCasterBlockEntity extends CasterBlockEntity {
    private static final String TAG_ALLOY = "alloy";
    /** What {@link #look} is under in the tag that clients are sent. */
    public static final String TAG_LOOK = "look";

    /** The recipe the player picked, or {@code null} for the first one there is. */
    @Nullable
    private ResourceLocation picked;
    private AlloyLook look = AlloyLook.EMPTY;

    public AlloyCasterBlockEntity(BlockPos pos, BlockState state) {
        super(ForgeweaveBlockEntities.ALLOY_CASTER.get(), pos, state);
    }

    @Override
    protected boolean takesItems() {
        return true;
    }

    @Override
    protected SimpleForgeweaveTrigger castTrigger() {
        return ForgeweaveCriteriaTriggers.ALLOY_CASTER_CAST.get();
    }

    // ------------------------------------------------------------------ the alloy

    /** The alloy for whatever comes in without asking for one, or {@code null} when nothing can be made at all. */
    @Nullable
    public Alloy pickedAlloy() {
        Alloy found = picked == null ? null : recipes().alloy(picked);
        return found != null ? found : recipes().alloys().stream().findFirst().orElse(null);
    }

    /** Picks an alloy by its recipe's id. Returns whether it is one on offer. */
    public boolean pickAlloy(ResourceLocation id) {
        if (recipes().alloy(id) == null) {
            return false;
        }
        picked = id;
        contentsChanged();
        return true;
    }

    /** Picks the alloy {@code step} further down the list. */
    public void turnTo(int step) {
        List<Alloy> alloys = recipes().alloys();
        if (!alloys.isEmpty()) {
            pickAlloy(alloys.get(Math.floorMod(alloys.indexOf(pickedAlloy()) + step, alloys.size())).id());
        }
    }

    @Nullable
    private Alloy alloyOf(CastTarget target) {
        return target.alloy() == null ? pickedAlloy() : recipes().alloy(target.alloy());
    }

    /** The alloy at work, or the picked one. */
    @Nullable
    private Alloy activeAlloy() {
        return alloyOf(batch != null ? batch.target() : pour != null ? pour.target : CastTarget.DEFAULT);
    }

    // ------------------------------------------------------------------ orders

    /**
     * Takes every one of {@code stacks} to make {@code alloy} of and cast it with {@code target}, or none
     * of them. The door for automation, see {@link SearedCasterBlockEntity#accept}.
     *
     * <p>Refuses when the alloy isn't on offer, when the cast isn't on the rack or doesn't take the alloy,
     * when an item is no part of the alloy, when there is no room, and when the items don't make a single
     * cast by themselves: such an order could never finish.
     *
     * @param target   a cast of its own, not the default
     * @param simulate answers without taking anything
     */
    @Override
    public boolean accept(List<ItemStack> stacks, CastTarget target, @Nullable ResourceLocation alloy, boolean simulate) {
        if (alloy == null) {
            return false;
        }
        CastTarget order = target.withAlloy(alloy);
        List<ItemStack> wanted = stacks.stream().filter(stack -> !stack.isEmpty()).toList();
        if (!target.isFixed() || wanted.isEmpty() || !wanted.stream().allMatch(stack -> canTake(stack, order))) {
            return false;
        }
        CasterHost host = host();
        Alloy wantedAlloy = recipes().alloy(alloy);
        if (host == null || wantedAlloy == null) {
            return false;
        }
        return plan(host, wantedAlloy, wanted, order).lacking() < 0 && input.insertAll(wanted, order, simulate);
    }

    @Override
    public List<CastTarget> ordersFor(List<ItemStack> stacks) {
        List<Alloy> alloys = recipes().alloys().stream()
                .filter(alloy -> stacks.stream().allMatch(stack -> isPartOf(stack, alloy))).toList();
        return castsOnRack().flatMap(cast -> alloys.stream().map(alloy -> cast.withAlloy(alloy.id()))).toList();
    }

    @Override
    public List<ItemStack> yieldOf(List<ItemStack> stacks, CastTarget order) {
        if (stacks.isEmpty() || !order.isFixed() || !stacks.stream().allMatch(stack -> canTake(stack, order))) {
            return List.of();
        }
        CasterHost host = host();
        if (host == null) {
            return List.of();
        }
        Alloy alloy = alloyOf(order);
        ItemStack result = recipes().casting(rack.find(order), alloy.product()).result();
        AlloyPlan plan = plan(host, alloy, stacks, order);
        return plan.lacking() >= 0 ? List.of() : List.of(result.copyWithCount(plan.casts() * result.getCount()));
    }

    @Override
    public CastTarget defaultOrder() {
        Alloy alloy = pickedAlloy();
        return alloy == null ? super.defaultOrder() : super.defaultOrder().withAlloy(alloy.id());
    }

    /** All the casts {@code stacks} are enough for by themselves, however many batches that takes. */
    private AlloyPlan plan(CasterHost host, Alloy alloy, List<ItemStack> stacks, CastTarget order) {
        CastingRecipe casting = recipes().casting(rack.find(order), alloy.product());
        return AlloyPlan.ofAll(ratio(alloy), alloy.recipe().result().getAmount(), casting.amount(),
                stacks.stream().map(stack -> supply(host, alloy, stack, stack.getCount())).toList());
    }

    /** Only what the target's alloy is made of. An item with a byproduct needs that to be part of the alloy too. */
    @Override
    public boolean canTake(ItemStack stack, CastTarget target) {
        if (level == null || level.isClientSide || !isEnabled()) {
            return false;
        }
        CasterHost host = host();
        CastRack.Position position = rack.find(target);
        Alloy alloy = alloyOf(target);
        return (host == null || host.casterHeat() != null) && position != null && alloy != null
                && recipes().casting(position, alloy.product()) != null && isPartOf(stack, alloy);
    }

    private boolean isPartOf(ItemStack stack, Alloy alloy) {
        MeltingRecipe melting = recipes().melting(stack);
        return melting != null && alloy.input(melting.fluid()) >= 0
                && melting.byproduct().map(byproduct -> alloy.input(byproduct.fluid()) >= 0).orElse(true);
    }

    /**
     * Keeps a free slot for every metal of the picked alloy that has none yet. A hopper full of cobalt
     * would otherwise take all nine and leave the ardite outside for good.
     */
    @Override
    public boolean mayOpenSlot(ItemStack stack) {
        Alloy alloy = pickedAlloy();
        MeltingRecipe melting = recipes().melting(stack);
        if (alloy == null || melting == null) {
            return false;
        }
        long free = IntStream.range(0, CasterInput.SLOTS).filter(slot -> input.getItem(slot).isEmpty()).count();
        long absent = alloy.recipe().inputs().stream().filter(fluid -> !fluid.is(melting.fluid()))
                .filter(fluid -> input.queue().stream().noneMatch(slot -> !input.target(slot).isFixed()
                        && fluid.is(fluidOf(input.getItem(slot))))).count();
        return free > absent;
    }

    private Fluid fluidOf(ItemStack stack) {
        MeltingRecipe melting = recipes().melting(stack);
        return melting == null ? Fluids.EMPTY : melting.fluid();
    }

    /**
     * The metal this Caster is short of comes here first, or a Hub could leave the cobalt in one Caster and
     * the ardite in the next. The one it has more of than it can use goes to the others.
     */
    @Override
    int turnFor(ItemStack stack) {
        CasterHost host = host();
        Alloy alloy = pickedAlloy();
        if (host == null || alloy == null) {
            return super.turnFor(stack);
        }
        List<FluidStack> metals = alloy.recipe().inputs();
        double[] parts = new double[metals.size()];
        for (int metal = 0; metal < parts.length; metal++) {
            parts[metal] = amountFor(leftovers, metals.get(metal).getFluid(), CastTarget.DEFAULT);
        }
        for (int slot : input.queue()) {
            ItemStack held = input.getItem(slot);
            if (!input.target(slot).isFixed() && isPartOf(held, alloy)) {
                AlloyPlan.Supply supply = supply(host, alloy, held, held.getCount());
                parts[supply.fluid()] += (double) supply.count() * supply.perItem();
            }
        }
        for (int metal = 0; metal < parts.length; metal++) {
            parts[metal] /= metals.get(metal).getAmount();
        }
        double mine = parts[alloy.input(recipes().melting(stack).fluid())];
        return mine < Arrays.stream(parts).max().orElse(0) ? 0 : mine > Arrays.stream(parts).min().orElse(0) ? 2 : super.turnFor(stack);
    }

    // ------------------------------------------------------------------ working

    @Override
    protected int work(CasterHost host) {
        MeltHeat heat = host.casterHeat();
        if (heat == null) {
            status = CasterStatus.stopped("no_heat"); // a reservoir
            return rest();
        }
        if (batch == null && pour == null) {
            giveOutSurplus(host);
        }
        return castInput(host, heat);
    }

    /**
     * Puts the items an order had too many of into the output. Every order brings enough for its own casts,
     * so what can't fill one once the casts are made is left over, and would only fill up the input.
     */
    private void giveOutSurplus(CasterHost host) {
        for (CastTarget order : input.queue().stream().map(input::target).filter(CastTarget::isFixed).distinct().toList()) {
            CastRack.Position position = rack.find(order);
            Alloy alloy = alloyOf(order);
            CastingRecipe casting = position == null || alloy == null ? null : recipes().casting(position, alloy.product());
            if (casting == null) {
                continue;
            }
            List<Integer> waiting = kinds(alloy, order);
            List<AlloyPlan.Supply> supplies = waiting.stream()
                    .map(from -> supply(host, alloy, input.getItem(from), input.available(from))).toList();
            if (waiting.isEmpty() || AlloyPlan.lacking(mix(alloy, casting, order), supplies) < 0) {
                continue;
            }
            for (int slot : waiting) {
                ItemStack surplus = input.getItem(slot).copyWithCount(1);
                int count = Math.min(input.available(slot), output.room(surplus));
                if (count > 0) {
                    input.take(slot, count);
                    output.add(surplus, count);
                }
            }
        }
    }

    @Nullable
    @Override
    protected CasterStatus tryStart(CasterHost host, MeltHeat heat, int slot) {
        ItemStack stack = input.getItem(slot);
        CastTarget target = input.target(slot);
        CastRack.Position position = rack.find(target);
        if (position == null) {
            return missing(target);
        }
        Alloy alloy = alloyOf(target);
        if (alloy == null) {
            return CasterStatus.stopped("no_alloy");
        }
        if (!isPartOf(stack, alloy)) {
            return CasterStatus.stopped("not_in_alloy", stack.getHoverName());
        }
        CastingRecipe casting = recipes().casting(position, alloy.product());
        if (casting == null) {
            return CasterStatus.stopped("cannot_cast", Alloy.name(alloy.product()), name(position));
        }
        if (output.room(casting.result()) < 1) {
            return CasterStatus.waiting("output_full");
        }
        if (unused(alloy) >= LEFTOVER_LIMIT) {
            return CasterStatus.waiting("leftovers_full");
        }
        List<Integer> waiting = kinds(alloy, target);
        List<AlloyPlan.Supply> supplies = waiting.stream()
                .map(from -> supply(host, alloy, input.getItem(from), input.available(from))).toList();
        AlloyPlan plan = AlloyPlan.of(mix(alloy, casting, target), supplies, slots(host));
        if (plan.lacking() >= 0) {
            return CasterStatus.stopped("needs_fluid", alloy.recipe().inputs().get(plan.lacking()).getHoverName());
        }
        if (plan.total() == 0) {
            pour = pourLeftovers(host, target); // the tanks hold enough already
            return null;
        }
        List<CasterBatch.Part> parts = new ArrayList<>();
        MeltingRecipe slowest = null;
        for (int index = 0; index < waiting.size(); index++) {
            if (plan.items().get(index) > 0) {
                CasterBatch.Part part = new CasterBatch.Part(input.getItem(waiting.get(index)), plan.items().get(index));
                MeltingRecipe melting = recipes().melting(part.item());
                if (slowest == null || melting.heatRequired() > slowest.heatRequired()) {
                    slowest = melting;
                    stack = part.item();
                }
                parts.add(part);
            }
        }
        MeltHeat.Step step = heat.heatStep(neededHeat(slowest));
        if (!canMelt(step)) {
            return tooCold(host, step, stack);
        }
        batch = new CasterBatch(parts, position.target().withAlloy(alloy.id()), target.isFixed());
        for (int index = 0; index < waiting.size(); index++) {
            if (plan.items().get(index) > 0) {
                input.take(waiting.get(index), plan.items().get(index));
            }
        }
        return null;
    }

    /** One slot for each kind of item {@code alloy} can use of those waiting for {@code target}, first come first. */
    private List<Integer> kinds(Alloy alloy, CastTarget target) {
        List<Integer> kinds = new ArrayList<>();
        for (int slot : input.queue()) {
            ItemStack stack = input.getItem(slot);
            if (input.target(slot).equals(target) && isPartOf(stack, alloy)
                    && kinds.stream().noneMatch(other -> ItemStack.isSameItemSameComponents(input.getItem(other), stack))) {
                kinds.add(slot);
            }
        }
        return kinds;
    }

    private AlloyPlan.Supply supply(CasterHost host, Alloy alloy, ItemStack stack, int count) {
        MeltingRecipe melting = recipes().melting(stack);
        return new AlloyPlan.Supply(alloy.input(melting.fluid()), count,
                SmelteryControllerBlockEntity.meltAmount(melting, host.casterYield()));
    }

    private static List<Integer> ratio(Alloy alloy) {
        return alloy.recipe().inputs().stream().map(FluidStack::getAmount).toList();
    }

    /** {@code alloy} going into {@code casting}, with what the tanks hold for {@code target} now. */
    private AlloyPlan.Mix mix(Alloy alloy, CastingRecipe casting, CastTarget target) {
        return new AlloyPlan.Mix(ratio(alloy), alloy.recipe().result().getAmount(), casting.amount(),
                alloy.recipe().inputs().stream().map(fluid -> amountFor(leftovers, fluid.getFluid(), target)).toList(),
                amountFor(leftovers, alloy.product(), target));
    }

    /** Mixes enough of {@code alloy} for {@code most} casts, or for as many as the tanks allow. Returns how many. */
    private int mixFor(Alloy alloy, CastingRecipe casting, CastTarget target, int most) {
        AlloyPlan.Mix mix = mix(alloy, casting, target);
        int casts = mix.casts(most);
        int times = Math.toIntExact(mix.mixesFor(casts));
        if (times > 0) {
            alloy.recipe().inputs().forEach(fluid -> take(leftovers, fluid.getFluid(), fluid.getAmount() * times));
            FluidStack made = alloy.recipe().result();
            leftovers.fill(made.copyWithAmount(made.getAmount() * times), IFluidHandler.FluidAction.EXECUTE);
        }
        return casts;
    }

    /** Only ever the target's own alloy. Metal that is short of a partner stays metal. */
    @Nullable
    @Override
    protected Pour pourLeftovers(CasterHost host, CastTarget target) {
        CastRack.Position position = rack.find(target);
        Alloy alloy = alloyOf(target);
        CastingRecipe casting = position == null || alloy == null ? null : recipes().casting(position, alloy.product());
        if (casting == null || output.room(casting.result()) < 1 || mixFor(alloy, casting, target, slots(host)) < 1) {
            return null;
        }
        Pour started = new Pour(alloy.product(), position.target().withAlloy(alloy.id()));
        started.order = target.isFixed();
        return started;
    }

    @Override
    protected boolean isMetalOf(CastTarget order, Fluid fluid) {
        Alloy alloy = alloyOf(order);
        return alloy != null && alloy.uses(fluid);
    }

    @Override
    protected boolean fillsACast(CastTarget order, CastRack.Position position, List<FluidStack> metal) {
        Alloy alloy = alloyOf(order);
        CastingRecipe casting = alloy == null ? null : recipes().casting(position, alloy.product());
        return casting != null && new AlloyPlan.Mix(ratio(alloy), alloy.recipe().result().getAmount(), casting.amount(),
                alloy.recipe().inputs().stream().map(fluid -> amountIn(metal, fluid.getFluid())).toList(),
                amountIn(metal, alloy.product())).casts(1) > 0;
    }

    private static int amountIn(List<FluidStack> metal, Fluid fluid) {
        return metal.stream().filter(held -> held.is(fluid)).mapToInt(FluidStack::getAmount).sum();
    }

    @Override
    protected Fluid batchFluid() {
        Alloy alloy = alloyOf(batch.target());
        return alloy == null ? Fluids.EMPTY : alloy.product();
    }

    @Override
    protected void fillCasts() {
        CastRack.Position position = rack.find(batch.target());
        Alloy alloy = alloyOf(batch.target());
        CastingRecipe casting = position == null || alloy == null ? null : recipes().casting(position, alloy.product());
        if (casting == null) {
            endBatch();
            return;
        }
        mixFor(alloy, casting, batch.askedFor(), batch.castsLeft());
        if (!pourBatch(position, alloy.product())) {
            endBatch();
        }
    }

    @Override
    protected CasterStatus melting(CasterHost host) {
        CastRack.Position position = rack.find(batch.target());
        Alloy alloy = alloyOf(batch.target());
        CastingRecipe casting = position == null || alloy == null ? null : recipes().casting(position, alloy.product());
        int casts = 0;
        if (casting != null) {
            AlloyPlan.Mix now = mix(alloy, casting, batch.askedFor());
            List<Integer> then = IntStream.range(0, now.ratio().size())
                    .mapToObj(index -> now.held().get(index) + batchAmount(host, alloy.recipe().inputs().get(index).getFluid())).toList();
            casts = new AlloyPlan.Mix(now.ratio(), now.result(), now.perCast(), then, now.heldAlloy()).casts(slots(host));
        }
        if (casts < 1) {
            return CasterStatus.melting(batch.item().getHoverName());
        }
        return CasterStatus.working(batch.isOrder() ? "order" : "casting", casts * casting.result().getCount(),
                casting.result().getHoverName());
    }

    /** How much of {@code fluid} the batch is going to melt into. */
    private int batchAmount(CasterHost host, Fluid fluid) {
        int amount = 0;
        for (CasterBatch.Part part : batch.parts()) {
            MeltingRecipe melting = recipes().melting(part.item());
            if (melting != null) {
                amount += melting.fluid() == fluid
                        ? SmelteryControllerBlockEntity.meltAmount(melting, host.casterYield()) * part.count() : 0;
                amount += melting.byproduct().filter(byproduct -> byproduct.fluid() == fluid)
                        .map(byproduct -> byproduct.amount() * part.count()).orElse(0);
            }
        }
        return amount;
    }

    /** The mB held that {@code alloy} has no use for. */
    private int unused(Alloy alloy) {
        return leftovers.fluids().stream().filter(fluid -> !alloy.uses(fluid.getFluid()))
                .mapToInt(fluid -> amountFor(leftovers, fluid.getFluid(), CastTarget.DEFAULT)).sum();
    }

    /** A pipe empties the side buffer and leaves the tanks alone. */
    @Override
    protected boolean mayDrain(FluidStack fluid) {
        Alloy alloy = activeAlloy();
        return (alloy == null || !alloy.uses(fluid.getFluid())) && super.mayDrain(fluid);
    }

    // ------------------------------------------------------------------ what the screen, the overlays and the block show

    /**
     * What tank {@code index} shows. While a batch melts, its metal rises in the tanks as the melt goes
     * on. It is still items until the batch is done, and breaking the block gives those back.
     */
    private int shownAmount(@Nullable CasterHost host, Alloy alloy, int index) {
        Fluid fluid = alloy.recipe().inputs().get(index).getFluid();
        int held = amountOf(leftovers, fluid);
        return host == null || batch == null || batch.isMolten() ? held
                : held + (int) ((long) batchAmount(host, fluid) * progress() / CasterView.FULL);
    }

    /** A tank is full with one ingot for every slot of the multiblock, and never smaller than a block. */
    private static int tankCapacity(@Nullable CasterHost host) {
        return Math.max(MeltingRecipe.VALUE_BLOCK, host == null ? 0 : slots(host) * MeltingRecipe.VALUE_INGOT);
    }

    @Override
    public CasterView view() {
        CasterHost host = host();
        Alloy active = activeAlloy();
        List<FluidStack> buffer = leftovers.fluids().stream()
                .filter(fluid -> active == null || active.input(fluid.getFluid()) < 0).toList();
        return view(host, buffer, LEFTOVER_LIMIT, -1, active == null ? AlloyView.NONE
                : new AlloyView(pickedAlloy().id(), active.id(),
                        IntStream.range(0, active.recipe().inputs().size()).mapToObj(index -> shownAmount(host, active, index)).toList(),
                        tankCapacity(host)));
    }

    @Override
    protected void showWorking() {
        super.showWorking();
        AlloyLook now = currentLook();
        if (!now.equals(look)) {
            look = now;
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    private AlloyLook currentLook() {
        Alloy alloy = activeAlloy();
        if (alloy == null) {
            return AlloyLook.EMPTY;
        }
        CasterHost host = host();
        List<AlloyLook.Window> windows = IntStream.range(0, alloy.recipe().inputs().size())
                .mapToObj(index -> AlloyLook.window(index, alloy.recipe().inputs().get(index).getFluid(),
                        shownAmount(host, alloy, index), tankCapacity(host))).toList();
        return new AlloyLook(windows, working ? alloy.product() : Fluids.EMPTY);
    }

    /** What the block's front shows. The one thing clients know of this block without its screen. */
    public AlloyLook look() {
        return look;
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        tag.put(TAG_LOOK, look.save());
        return tag;
    }

    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory playerInventory, Player player) {
        return new AlloyCasterMenu(containerId, playerInventory, ContainerLevelAccess.create(level, worldPosition), this);
    }

    // ------------------------------------------------------------------ persistence

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (picked != null) {
            tag.putString(TAG_ALLOY, picked.toString());
        }
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        picked = tag.contains(TAG_ALLOY) ? ResourceLocation.tryParse(tag.getString(TAG_ALLOY)) : null;
        if (tag.contains(TAG_LOOK, Tag.TAG_COMPOUND)) {
            look = AlloyLook.load(tag.getCompound(TAG_LOOK)); // only in what clients are sent
        }
    }
}
