package dev.gkissel.forgeweave.block;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;

/**
 * The seared pillar: a {@link TieredSearedBlock} that lies along the axis it was placed on, like a log.
 * The tier wave sets {@link SearedTier#TIER} alone, so a pillar keeps its axis when its core changes.
 */
public class SearedPillarBlock extends RotatedPillarBlock {
    public SearedPillarBlock(Properties properties) {
        super(properties);
        registerDefaultState(SearedTier.standard(defaultBlockState()));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(SearedTier.TIER);
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        SearedTier.flip(state, level, pos);
    }
}
