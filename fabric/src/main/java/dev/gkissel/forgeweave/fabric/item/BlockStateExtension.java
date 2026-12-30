package dev.gkissel.forgeweave.fabric.item;

import net.minecraft.core.BlockPos;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.state.BlockState;

import javax.annotation.Nullable;

/** Added to {@code BlockState}. */
public interface BlockStateExtension {
    @Nullable
    default Integer getBeaconColorMultiplier(LevelReader level, BlockPos pos, BlockPos beaconPos) {
        BlockState self = (BlockState) (Object) this;
        return self.getBlock().getBeaconColorMultiplier(self, level, pos, beaconPos);
    }

    /**
     * What a tool that can do {@code ability} turns the block into, or null.
     *
     * @param simulate leaves out what else the change does, such as the roots that fall out of rooted dirt
     */
    @Nullable
    default BlockState getToolModifiedState(UseOnContext context, ItemAbility ability, boolean simulate) {
        return context.getItemInHand().canPerformAction(ability)
                ? ToolTransforms.result((BlockState) (Object) this, context, ability, simulate) : null;
    }
}
