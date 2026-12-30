package dev.gkissel.forgeweave.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

import dev.gkissel.forgeweave.trait.ForgeweaveTraits;

/** A mined block for {@code Trait#exhaustionCut}, see {@link PlayerMixin}. */
@Mixin(Block.class)
abstract class BlockMixin {

    @ModifyConstant(method = "playerDestroy", constant = @Constant(floatValue = 0.005F))
    private float forgeweave$saveExhaustion(float exhaustion, Level level, Player player, BlockPos pos, BlockState state,
            BlockEntity blockEntity, ItemStack tool) {
        return ForgeweaveTraits.exhaustion(player, exhaustion);
    }
}
