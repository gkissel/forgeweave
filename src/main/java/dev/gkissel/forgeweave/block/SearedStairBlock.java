package dev.gkissel.forgeweave.block;

import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;

/** Seared stairs. No core paints them; a player can craft a look onto them, see {@link SearedTier#TRIM_LOOK}. */
public class SearedStairBlock extends StairBlock {
    public SearedStairBlock(BlockState base, Properties properties) {
        super(base, properties);
        registerDefaultState(defaultBlockState().setValue(SearedTier.TRIM_LOOK, SearedLook.STANDARD));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(SearedTier.TRIM_LOOK);
    }

    @Override
    public ItemStack getCloneItemStack(LevelReader level, BlockPos pos, BlockState state, boolean includeData) {
        return SearedLook.picked(super.getCloneItemStack(level, pos, state, includeData), state);
    }
}
