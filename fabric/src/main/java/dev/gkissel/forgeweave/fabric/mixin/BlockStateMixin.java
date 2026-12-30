package dev.gkissel.forgeweave.fabric.mixin;

import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.state.BlockState;

import dev.gkissel.forgeweave.fabric.item.BlockStateExtension;

@Mixin(BlockState.class)
abstract class BlockStateMixin implements BlockStateExtension {

    @Override
    @Nullable
    public Integer getBeaconColorMultiplier(LevelReader level, BlockPos pos, BlockPos beaconPos) {
        BlockState self = (BlockState) (Object) this;
        return self.getBlock().getBeaconColorMultiplier(self, level, pos, beaconPos);
    }
}
