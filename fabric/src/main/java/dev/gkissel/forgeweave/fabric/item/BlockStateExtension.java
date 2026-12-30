package dev.gkissel.forgeweave.fabric.item;

import org.jspecify.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.state.BlockState;

/** Added to {@code BlockState}, where {@code BlockStateMixin} passes it on to the block. */
public interface BlockStateExtension {
    @Nullable
    default Integer getBeaconColorMultiplier(LevelReader level, BlockPos pos, BlockPos beaconPos) {
        throw new AssertionError("BlockStateMixin did not apply");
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
