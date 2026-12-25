package dev.gkissel.forgeweave.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.world.Containers;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/** The block both Casters share (issue #986), see {@link CasterBlockEntity}. */
public abstract class CasterBlock extends CasterPartBlock {
    protected CasterBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected boolean hasAnalogOutputSignal(BlockState state) {
        return true;
    }

    @Override
    protected int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof CasterBlockEntity caster ? caster.comparatorStrength() : 0;
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        CasterBlockEntity caster = !state.is(newState.getBlock())
                && level.getBlockEntity(pos) instanceof CasterBlockEntity removed ? removed : null;
        if (caster != null) {
            Containers.dropContents(level, pos,
                    NonNullList.of(ItemStack.EMPTY, caster.itemsToDrop().toArray(ItemStack[]::new)));
            level.updateNeighbourForOutputSignal(pos, this);
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
        if (caster != null) {
            caster.tellHubs();
        }
    }
}
