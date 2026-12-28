package dev.gkissel.forgeweave.block;

import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;

/** A seared slab. No core paints it; a player can craft a look onto it, see {@link SearedTier#TRIM_LOOK}. */
public class SearedSlabBlock extends SlabBlock {
    public SearedSlabBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(SearedTier.TRIM_LOOK, SearedLook.STANDARD));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(SearedTier.TRIM_LOOK);
    }

    /** Two halves make a double slab only in the same look, as two halves of different blocks never do. */
    @Override
    protected boolean canBeReplaced(BlockState state, BlockPlaceContext context) {
        return super.canBeReplaced(state, context)
                && SearedLook.placed(state, context.getItemInHand()) == state.getValue(SearedTier.TRIM_LOOK);
    }

    @Override
    public ItemStack getCloneItemStack(LevelReader level, BlockPos pos, BlockState state, boolean includeData) {
        return SearedLook.picked(super.getCloneItemStack(level, pos, state, includeData), state);
    }
}
