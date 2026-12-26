package dev.gkissel.forgeweave.block;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** The Caster Hub (issue #986). See {@link CasterHubBlockEntity} for what it does. */
public class CasterHubBlock extends CasterPartBlock {
    public CasterHubBlock(Properties properties) {
        super(properties);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return ForgeweaveBlockEntities.CASTER_HUB.get().create(pos, state);
    }
}
