package dev.gkissel.forgeweave.block;

import javax.annotation.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.TransparentBlock;
import net.minecraft.world.level.block.state.BlockState;

/** A borderless clear glass (issue #1282). It tints a beacon beam the way its bordered form does. */
public class BorderlessGlassBlock extends TransparentBlock {

    private final Block bordered;

    public BorderlessGlassBlock(Block bordered, Properties properties) {
        super(properties);
        this.bordered = bordered;
    }

    @Nullable
    @Override
    public Integer getBeaconColorMultiplier(BlockState state, LevelReader level, BlockPos pos, BlockPos beaconPos) {
        return bordered.defaultBlockState().getBeaconColorMultiplier(level, pos, beaconPos);
    }
}
