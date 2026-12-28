package dev.gkissel.forgeweave.gametest.hook;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

import net.neoforged.neoforge.common.extensions.IBlockExtension;

/** A block that answers the block-side methods Forgeweave's own blocks do. */
public class HookProbeBlock extends Block implements IBlockExtension {

    public static final int BEAM = 0xFF123456;

    public HookProbeBlock(Properties properties) {
        super(properties);
    }

    @Override
    public Integer getBeaconColorMultiplier(BlockState state, LevelReader level, BlockPos pos, BlockPos beaconPos) {
        return BEAM;
    }

    @Override
    public boolean isStickyBlock(BlockState state) {
        return true;
    }

    @Override
    public float getBounceRestitution(Level level, BlockPos pos, BlockState state, Entity entity) {
        return 0.75F;
    }
}
