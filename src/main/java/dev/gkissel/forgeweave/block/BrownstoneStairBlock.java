package dev.gkissel.forgeweave.block;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * A brownstone stairs block. Upstream's stairs are plain {@code BlockStairs}, which in 1.12 hands
 * {@code onEntityWalk} to its base block, so they carry {@link BrownstoneBlock}'s walking boost.
 * 1.21's {@link StairBlock} no longer forwards {@code stepOn}, so this does it by hand.
 */
public class BrownstoneStairBlock extends StairBlock {

    public BrownstoneStairBlock(BlockState base, Properties properties) {
        super(base, properties);
    }

    @Override
    public void stepOn(Level level, BlockPos pos, BlockState state, Entity entity) {
        BrownstoneBlock.boost(entity);
        super.stepOn(level, pos, state, entity);
    }
}
