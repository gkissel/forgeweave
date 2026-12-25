package dev.gkissel.forgeweave.compat.scc;

import java.util.List;
import java.util.stream.Stream;

import javax.annotation.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.items.IItemHandler;

import de.scc.calculator.api.SccMachines;

import dev.gkissel.forgeweave.block.AlloyCasterBlockEntity;
import dev.gkissel.forgeweave.block.CasterHubBlockEntity;
import dev.gkissel.forgeweave.block.SearedCasterBlockEntity;
import dev.gkissel.forgeweave.caster.SideMode;

/**
 * The two Casters and the Caster Hub as machines Super Cool Calculator can ask, see {@link SccPort}. Only
 * {@code CompatBlockEntities} may name this class, and only once the mod is known to be there.
 *
 * <p>SCC empties every tank it can reach into its network. The leftovers of a Caster belong to the casts
 * still to come, so its calculators don't see them. Pipes on other faces do.
 */
public final class SccCasters {
    public static SearedCasterBlockEntity seared(BlockPos pos, BlockState state) {
        return new Seared(pos, state);
    }

    public static AlloyCasterBlockEntity alloy(BlockPos pos, BlockState state) {
        return new Alloy(pos, state);
    }

    public static CasterHubBlockEntity hub(BlockPos pos, BlockState state) {
        return new Hub(pos, state);
    }

    private interface Ported extends SccMachines.Machine {
        SccPort port();

        @Override
        default boolean sccRunsStep(String type, String id) {
            return port().runsStep(id);
        }

        @Override
        default void sccStepPushed(String type, String id) {
            port().stepPushed(id);
        }

        @Override
        default List<ItemStack> sccHeldTools() {
            return port().heldTools();
        }
    }

    private static final class Seared extends SearedCasterBlockEntity implements Ported {
        private final SccPort port = new SccPort(this, stacks -> handBack(stacks, SccPort.MODID));

        private Seared(BlockPos pos, BlockState state) {
            super(pos, state);
        }

        @Override
        public SccPort port() {
            return port;
        }

        @Nullable
        @Override
        protected IItemHandler itemHandlerAt(@Nullable Direction side) {
            SideMode mode = port.modeAt(side);
            return mode == null ? super.itemHandlerAt(side) : port.view(itemHandler(mode, () -> SccPort.MODID), mode);
        }

        @Nullable
        @Override
        protected IFluidHandler fluidHandlerAt(@Nullable Direction side) {
            return port.modeAt(side) == null ? super.fluidHandlerAt(side) : null;
        }

        @Override
        public int workTick() {
            port.settle();
            return super.workTick();
        }

        @Override
        protected List<ItemStack> itemsToDrop() {
            return Stream.concat(super.itemsToDrop().stream(), port.staged().stream()).toList();
        }

        @Override
        protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
            port.save(tag);
            super.saveAdditional(tag, registries);
        }

        @Override
        protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
            super.loadAdditional(tag, registries);
            port.load(tag);
        }
    }

    private static final class Alloy extends AlloyCasterBlockEntity implements Ported {
        private final SccPort port = new SccPort(this, stacks -> handBack(stacks, SccPort.MODID));

        private Alloy(BlockPos pos, BlockState state) {
            super(pos, state);
        }

        @Override
        public SccPort port() {
            return port;
        }

        @Nullable
        @Override
        protected IItemHandler itemHandlerAt(@Nullable Direction side) {
            SideMode mode = port.modeAt(side);
            return mode == null ? super.itemHandlerAt(side) : port.view(itemHandler(mode, () -> SccPort.MODID), mode);
        }

        @Nullable
        @Override
        protected IFluidHandler fluidHandlerAt(@Nullable Direction side) {
            return port.modeAt(side) == null ? super.fluidHandlerAt(side) : null;
        }

        @Override
        public int workTick() {
            port.settle();
            return super.workTick();
        }

        @Override
        protected List<ItemStack> itemsToDrop() {
            return Stream.concat(super.itemsToDrop().stream(), port.staged().stream()).toList();
        }

        @Override
        protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
            port.save(tag);
            super.saveAdditional(tag, registries);
        }

        @Override
        protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
            super.loadAdditional(tag, registries);
            port.load(tag);
        }
    }

    private static final class Hub extends CasterHubBlockEntity implements Ported {
        private final SccPort port = new SccPort(this, stacks -> handBack(stacks, SccPort.MODID));

        private Hub(BlockPos pos, BlockState state) {
            super(pos, state);
        }

        @Override
        public SccPort port() {
            return port;
        }

        @Nullable
        @Override
        protected IItemHandler itemHandlerAt(@Nullable Direction side) {
            SideMode mode = port.modeAt(side);
            return mode == null ? super.itemHandlerAt(side) : port.view(itemHandler(mode, () -> SccPort.MODID), mode);
        }

        @Nullable
        @Override
        protected IFluidHandler fluidHandlerAt(@Nullable Direction side) {
            return port.modeAt(side) == null ? super.fluidHandlerAt(side) : null;
        }

        @Override
        public int workTick() {
            port.settle();
            return super.workTick();
        }

        @Override
        protected List<ItemStack> itemsToDrop() {
            return Stream.concat(super.itemsToDrop().stream(), port.staged().stream()).toList();
        }

        @Override
        protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
            port.save(tag);
            super.saveAdditional(tag, registries);
        }

        @Override
        protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
            super.loadAdditional(tag, registries);
            port.load(tag);
        }
    }

    private SccCasters() {}
}
