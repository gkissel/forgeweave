package dev.gkissel.forgeweave.block;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

import javax.annotation.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;

import net.neoforged.neoforge.fluids.FluidStack;

import dev.gkissel.forgeweave.advancement.ForgeweaveCriteriaTriggers;
import dev.gkissel.forgeweave.advancement.SimpleForgeweaveTrigger;
import dev.gkissel.forgeweave.caster.AlloyView;
import dev.gkissel.forgeweave.caster.CastRack;
import dev.gkissel.forgeweave.caster.CastTarget;
import dev.gkissel.forgeweave.caster.CasterBatch;
import dev.gkissel.forgeweave.caster.CasterStatus;
import dev.gkissel.forgeweave.caster.CasterView;
import dev.gkissel.forgeweave.casting.CastingRecipe;
import dev.gkissel.forgeweave.menu.SearedCasterMenu;
import dev.gkissel.forgeweave.recipe.MeltingRecipe;

/**
 * The seared Caster (issue #986): melts items and casts their metal, or casts straight from the
 * multiblock's tank. {@link CasterBlockEntity} has how it works; this is what goes into a batch and the
 * tank mode, which the Alloy Caster doesn't have.
 */
public class SearedCasterBlockEntity extends CasterBlockEntity {
    private static final String TAG_FROM_TANK = "from_tank";
    private static final String TAG_PICKED_FLUID = "picked_fluid";

    private boolean fromTank;
    /** The tank fluid the player picked, or {@link Fluids#EMPTY} for whatever lies at the bottom. */
    private Fluid pickedFluid = Fluids.EMPTY;

    public SearedCasterBlockEntity(BlockPos pos, BlockState state) {
        super(ForgeweaveBlockEntities.SEARED_CASTER.get(), pos, state);
    }

    /** A reservoir has no heat and a furnace has no tank, so there the source isn't a choice. */
    @Override
    protected void attachedTo(CasterHost host) {
        if (host.casterHeat() == null) {
            fromTank = true;
        } else if (host.casterTank() == null) {
            fromTank = false;
        }
    }

    @Override
    protected boolean takesItems() {
        return !fromTank;
    }

    @Override
    protected SimpleForgeweaveTrigger castTrigger() {
        return ForgeweaveCriteriaTriggers.CASTER_CAST.get();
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

    /** An alloy is the Alloy Caster's work. */
    @Override
    public boolean accept(List<ItemStack> stacks, CastTarget target, @Nullable ResourceLocation alloy, boolean simulate) {
        return alloy == null && accept(stacks, target, simulate);
    }

    @Override
    public List<CastTarget> ordersFor(List<ItemStack> stacks) {
        return castsOnRack().toList();
    }

    @Override
    public List<ItemStack> yieldOf(List<ItemStack> stacks, CastTarget order) {
        if (stacks.isEmpty() || !stacks.stream().allMatch(stack -> canTake(stack, order))) {
            return List.of();
        }
        CasterHost host = host();
        if (host == null) {
            return List.of();
        }
        Map<Fluid, Integer> metals = new IdentityHashMap<>();
        for (ItemStack stack : stacks) {
            MeltingRecipe melting = recipes().melting(stack);
            metals.merge(melting.fluid(),
                    SmelteryControllerBlockEntity.meltAmount(melting, host.casterYield()) * stack.getCount(), Integer::sum);
            melting.byproduct().ifPresent(byproduct ->
                    metals.merge(byproduct.fluid(), byproduct.amount() * stack.getCount(), Integer::sum));
        }
        CastRack.Position position = rack.find(order);
        List<ItemStack> results = new ArrayList<>();
        for (Map.Entry<Fluid, Integer> metal : metals.entrySet()) {
            CastingRecipe casting = recipes().casting(position, metal.getKey());
            int casts = metal.getValue() / casting.amount();
            if (casts > 0) {
                results.add(casting.result().copyWithCount(casts * casting.result().getCount()));
            }
        }
        return results;
    }

    @Override
    public boolean canTake(ItemStack stack, CastTarget target) {
        if (level == null || level.isClientSide || fromTank || !isEnabled()) {
            return false;
        }
        CastRack.Position position = rack.find(target);
        return position != null && recipes().canCast(stack, position);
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

    // ------------------------------------------------------------------ own input

    @Override
    protected int work(CasterHost host) {
        MeltHeat heat = host.casterHeat();
        return fromTank || heat == null ? castFromTank(host) : castInput(host, heat);
    }

    @Nullable
    @Override
    protected Pour pourLeftovers(CasterHost host, CastTarget target) {
        CastRack.Position position = rack.find(target);
        for (FluidStack fluid : leftovers.fluids()) {
            CastingRecipe recipe = position == null ? null : recipes().casting(position, fluid.getFluid());
            if (recipe != null && amountFor(leftovers, fluid.getFluid(), target) >= recipe.amount() && output.room(recipe.result()) > 0) {
                Pour started = new Pour(fluid.getFluid(), position.target());
                started.order = target.isFixed();
                return started;
            }
        }
        return null;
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
        MeltingRecipe melting = recipes().melting(stack);
        if (melting == null || !recipes().canCast(stack, position)) {
            return CasterStatus.stopped("cannot_cast", stack.getHoverName(), name(position));
        }
        CastingRecipe casting = recipes().casting(position, melting.fluid());
        if (output.room(casting.result()) < 1) {
            return CasterStatus.waiting("output_full");
        }
        int held = amountFor(leftovers, melting.fluid(), target);
        int all = leftovers.fluids().stream().mapToInt(fluid -> amountFor(leftovers, fluid.getFluid(), target)).sum();
        // A fluid still short of one cast never counts against itself, or it could never get there.
        if (all - (held < casting.amount() ? held : 0) >= LEFTOVER_LIMIT) {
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

    @Override
    protected CasterStatus melting(CasterHost host) {
        MeltingRecipe melting = recipes().melting(batch.item());
        CastRack.Position position = rack.find(batch.target());
        CastingRecipe recipe = position == null ? null : recipes().casting(position, melting.fluid());
        if (recipe == null) {
            return CasterStatus.melting(batch.item().getHoverName());
        }
        long fluid = (long) SmelteryControllerBlockEntity.meltAmount(melting, host.casterYield()) * batch.count()
                + amountFor(leftovers, melting.fluid(), batch.askedFor());
        int casts = (int) Math.min(slots(host), fluid / recipe.amount());
        return CasterStatus.working(batch.isOrder() ? "order" : "casting", casts * recipe.result().getCount(),
                recipe.result().getHoverName());
    }

    @Override
    protected Fluid batchFluid() {
        MeltingRecipe melting = recipes().melting(batch.item());
        return melting == null ? Fluids.EMPTY : melting.fluid();
    }

    @Override
    protected void fillCasts() {
        CastRack.Position position = rack.find(batch.target());
        MeltingRecipe melting = recipes().melting(batch.item());
        if (position == null || melting == null) {
            endBatch();
            return;
        }
        boolean stuck = pourBatch(position, melting.fluid());
        if (melting.byproduct().isPresent()) {
            stuck |= pourBatch(position, melting.byproduct().get().fluid());
        }
        if (!stuck) {
            endBatch();
        }
    }

    @Override
    protected boolean isMetalOf(CastTarget order, Fluid fluid) {
        if (pour != null) {
            return pour.fluid == fluid;
        }
        MeltingRecipe melting = batch == null ? null : recipes().melting(batch.item());
        return melting != null && (melting.fluid() == fluid
                || melting.byproduct().map(byproduct -> byproduct.fluid() == fluid).orElse(false));
    }

    @Override
    protected boolean fillsACast(CastTarget order, CastRack.Position position, List<FluidStack> metal) {
        return metal.stream().anyMatch(fluid -> {
            CastingRecipe casting = recipes().casting(position, fluid.getFluid());
            return casting != null && fluid.getAmount() >= casting.amount();
        });
    }

    // ------------------------------------------------------------------ casting from the tank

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

    /** Like {@link #rest()}, with the multiblock asked to call when its tank changes. */
    private int restUntilTankChanges(CasterHost host) {
        host.casterWaiters().add(worldPosition);
        return rest();
    }

    // ------------------------------------------------------------------ what the screen and the overlays read

    @Override
    public CasterView view() {
        CasterHost host = host();
        SmelteryTank tank = host == null ? null : host.casterTank();
        boolean showsTank = fromTank && tank != null;
        List<FluidStack> shown = (showsTank ? tank : leftovers).fluids();
        Fluid drawn = showsTank ? tankFluid(tank) : Fluids.EMPTY;
        int picked = drawn == Fluids.EMPTY ? -1 : IntStream.range(0, shown.size())
                .filter(index -> shown.get(index).is(drawn)).findFirst().orElse(-1);
        return view(host, shown, showsTank ? tank.getCapacity() : LEFTOVER_LIMIT, picked, AlloyView.NONE);
    }

    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory playerInventory, Player player) {
        return new SearedCasterMenu(containerId, playerInventory, ContainerLevelAccess.create(level, worldPosition), this);
    }

    // ------------------------------------------------------------------ persistence

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putBoolean(TAG_FROM_TANK, fromTank);
        if (pickedFluid != Fluids.EMPTY) {
            tag.putString(TAG_PICKED_FLUID, BuiltInRegistries.FLUID.getKey(pickedFluid).toString());
        }
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        fromTank = tag.getBoolean(TAG_FROM_TANK);
        pickedFluid = fluid(tag.getString(TAG_PICKED_FLUID));
    }
}
