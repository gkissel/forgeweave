package dev.gkissel.forgeweave.block;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * A brownstone slab. Upstream's {@code BlockBrownstoneSlab} and {@code BlockBrownstoneSlab2} each
 * repeat {@link BrownstoneBlock}'s walking boost, so this does too.
 */
public class BrownstoneSlabBlock extends SlabBlock {

    public BrownstoneSlabBlock(Properties properties) {
        super(properties);
    }

    @Override
    public void stepOn(Level level, BlockPos pos, BlockState state, Entity entity) {
        BrownstoneBlock.boost(entity);
        super.stepOn(level, pos, state, entity);
    }
}
