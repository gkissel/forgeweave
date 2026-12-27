package dev.gkissel.forgeweave.api.smithing;

import java.util.List;
import java.util.Optional;

import org.jetbrains.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;

/**
 * Forgeweave's blocks, worked without a player. Get it from {@link ForgeweaveSmithing#stations()}, which
 * also has the rules on threads, null and claims.
 *
 * <p>Items, fluids and energy go in and out of the smeltery, the casting blocks and the Casters through
 * NeoForge's own block capabilities, so there is nothing for that here. {@code docs/addons.md} lists what
 * each block offers.
 *
 * <p>No method loads a chunk. A block in one that isn't loaded counts as not being there.
 *
 * <p>Provisional for one minor release, see {@link ForgeweaveSmithing}. Forgeweave implements this; another
 * mod only calls it, and a method added later is not a breaking change.
 */
public interface Stations {

    /**
     * Does what a player does by putting {@code inputs} into the station at {@code station} and taking the
     * result. The block and the inputs decide what that is, and {@link StationResult#action} says it:
     *
     * <ul>
     *   <li><b>Tool Station and Tool Forge, building:</b> one part per slot, in the order of
     *       {@link GearType#parts}.
     *   <li><b>Tool Station and Tool Forge, working on a finished tool:</b> the tool, then up to five stacks
     *       that repair it, replace parts of it, or are what a modifier takes.
     *   <li><b>Part Builder:</b> the pattern, then one or two stacks of material. The pattern isn't used up.
     *   <li><b>Stencil Table:</b> a blank pattern, or a cut one if the server lets those be cut again.
     *       {@code choice} is the item id of the pattern to cut.
     *   <li><b>Modifier Worktable:</b> the tool, then the two reagent slots. To take a level off a modifier or to
     *       move one, {@code choice} is its id. A compass in the first slot moves it on, and one in the second
     *       slot, with an empty stack in the first, moves it back.
     * </ul>
     *
     * <p>The inputs stay yours. With {@code simulate} they aren't touched. Without it, what the work costs is
     * taken off them with {@link ItemStack#shrink}, and {@link StationResult#output} and
     * {@link StationResult#returned} are yours to store. On a refusal nothing changes. The items a player
     * left in the station play no part and stay there.
     *
     * <p>A stack that belongs to someone's item handler must not be shrunk. Simulate with those, take
     * {@link StationResult#used} out of the handler, and work with what you took.
     *
     * <p>A player's advancements and statistics aren't touched, even if {@code worker} is a player.
     *
     * @param inputs   may hold empty stacks for empty slots, but not the same stack object twice
     * @param choice   what a player picks from the station's buttons, one of {@link #choices}. Only the Stencil
     *                 Table and the Modifier Worktable read it, and without it they make nothing where a player
     *                 would have to pick first
     * @param worker   who does it, for the sound. {@code null} if nobody does
     * @param simulate whether to only say what would happen
     * @throws IllegalArgumentException for more inputs than the station has slots, or the same stack twice
     */
    StationResult work(ServerLevel level, BlockPos station, List<ItemStack> inputs, @Nullable ResourceLocation choice,
            @Nullable LivingEntity worker, boolean simulate);

    /** {@link #work(ServerLevel, BlockPos, List, ResourceLocation, LivingEntity, boolean)} where there is nothing to choose. */
    default StationResult work(ServerLevel level, BlockPos station, List<ItemStack> inputs, @Nullable LivingEntity worker,
            boolean simulate) {
        return work(level, station, inputs, null, worker, simulate);
    }

    /**
     * What can be chosen at that station: every pattern a Stencil Table cuts, or the modifiers a Modifier
     * Worktable offers for {@code inputs}, in the order of its buttons. Empty at any other station.
     */
    List<ResourceLocation> choices(ServerLevel level, BlockPos station, List<ItemStack> inputs);

    // ------------------------------------------------------------------ blocks a player clicks

    /**
     * Takes what an empty hand gets out of a block that pipes can't have. That is the result of a casting table
     * or basin and, once that is gone, the cast. It is also whatever hangs on a drying rack, dry or not, and one
     * stack that still waits to be melted in a Caster.
     *
     * @return what was taken, yours to store. Empty if there is nothing, or while there is fluid on the table
     */
    ItemStack takeByHand(ServerLevel level, BlockPos pos, boolean simulate);

    /** Whether the faucet at {@code faucet} is pouring. False without a faucet. */
    boolean isPouring(ServerLevel level, BlockPos faucet);

    /**
     * Opens or closes a faucet. An open one pours until the block below is full or the one behind it is empty,
     * so for one cast it is enough to open it. Closing lets the 144 mB on their way land first. A redstone signal
     * opens it again.
     *
     * @return whether it pours now, or for closing, whether there is a faucet
     */
    boolean setPouring(ServerLevel level, BlockPos faucet, boolean pour);

    /** What one side of a seared channel, a Caster or a Caster Hub lets through, or empty for any other block. */
    Optional<Flow> flow(ServerLevel level, BlockPos pos, Direction side);

    /**
     * Sets one side of a seared channel, a Caster or a Caster Hub.
     *
     * @return whether that side can be set so. A channel's side needs something to connect to, its bottom only lets
     *         fluid out, and a Caster has nothing to set on the side that looks into the smeltery
     */
    boolean setFlow(ServerLevel level, BlockPos pos, Direction side, Flow flow);

    /** Whether the energized tank at {@code tank} is in overdrive. False without one. */
    boolean isOverdriven(ServerLevel level, BlockPos tank);

    /** Switches overdrive on or off. Returns whether that is done, which it isn't while the server has energized tanks off. */
    boolean setOverdrive(ServerLevel level, BlockPos tank, boolean overdrive);

    // ------------------------------------------------------------------ smeltery

    /** The smeltery whose core is at {@code core}, or empty if there is no core there. */
    Optional<SmelteryState> smeltery(ServerLevel level, BlockPos core);

    /** What one of {@code stack} melts into in that smeltery, or empty if it doesn't melt or there is no core. */
    Optional<Melting> melting(ServerLevel level, BlockPos core, ItemStack stack);

    /**
     * Moves {@code fluid} to the bottom of the smeltery, where a drain or a faucet takes from first. A pipe
     * that asks a drain for a particular fluid gets it without this. Works for a seared reservoir as well.
     *
     * @return whether the smeltery holds that fluid
     */
    boolean pourFirst(ServerLevel level, BlockPos core, Fluid fluid);

    /**
     * Switches a smeltery's alloying on or off. Switching it on combines what is there right away.
     *
     * @return whether that is done, which it isn't while the server has smelteries off
     */
    boolean setAlloying(ServerLevel level, BlockPos core, boolean alloying);

    // ------------------------------------------------------------------ Casters

    /** The seared Caster or Alloy Caster at {@code caster}, or empty if there is none. */
    Optional<CasterState> caster(ServerLevel level, BlockPos caster);

    /**
     * Selects the cast for everything that comes in from now on.
     *
     * @param cast one of {@link CasterState#casts}; {@link PartInfo#cast} has the one for a part
     * @return whether that Caster has the cast
     */
    boolean setCast(ServerLevel level, BlockPos caster, Item cast);

    /**
     * Selects what an Alloy Caster makes.
     *
     * @param alloy one of {@link CasterState#alloys}
     * @return whether that Caster offers the alloy
     */
    boolean setAlloy(ServerLevel level, BlockPos caster, ResourceLocation alloy);

    /**
     * Selects where a seared Caster gets its metal from.
     *
     * <p>From the smeltery it casts as many at a time as the metal there and its slots allow, and goes on until
     * the metal or the room for results runs out. For a certain number of parts, let it melt items instead and
     * put in only as much metal as they cost.
     *
     * @param tankFluid a fluid that is in the smeltery right now, to cast that from there, or {@code null}
     *                  to melt the items put into the Caster
     * @return whether that Caster now does so. An Alloy Caster only takes items, and a seared Caster in a
     *         multiblock without heat or without a tank has no choice either
     */
    boolean setSource(ServerLevel level, BlockPos caster, @Nullable Fluid tankFluid);

    /** Whether the Caster or Caster Hub at {@code pos} moves items by itself, or empty if there is none. */
    Optional<ItemMoving> itemMoving(ServerLevel level, BlockPos pos);

    /** Sets what {@link #itemMoving} reads. Returns whether there is a Caster or a Hub. */
    boolean setItemMoving(ServerLevel level, BlockPos pos, ItemMoving moving);
}
