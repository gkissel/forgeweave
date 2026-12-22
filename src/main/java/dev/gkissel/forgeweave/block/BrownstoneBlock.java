package dev.gkissel.forgeweave.block;

import java.util.List;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * One brownstone variant, ported from upstream 1.12's {@code BlockBrownstone} (NOTICE.md). Upstream
 * keeps all 12 variants on one {@code PropertyEnum} block; Forgeweave splits them into one block
 * each, the same way the seared family does.
 *
 * <p>Upstream's {@code onEntityWalk} multiplies the walker's horizontal motion by 1.25 every tick it
 * moves on the block, or by 1.20 while it is in water. {@link #stepOn} is the 1.21 name for the same
 * hook. The two slab blocks carry the same override upstream ({@link BrownstoneSlabBlock}), and
 * 1.12's stairs forward it to their base block ({@link BrownstoneStairBlock}), so every brownstone
 * shape speeds you up.
 */
public class BrownstoneBlock extends Block {

    /** Upstream's {@code motionX/motionZ *= 1.25} on land. */
    public static final double LAND_BOOST = 1.25;
    /** Upstream's {@code motionX/motionZ *= 1.20} while {@code isInWater()}. */
    public static final double WATER_BOOST = 1.20;

    public BrownstoneBlock(Properties properties) {
        super(properties);
    }

    @Override
    public void stepOn(Level level, BlockPos pos, BlockState state, Entity entity) {
        boost(entity);
        super.stepOn(level, pos, state, entity);
    }

    /** Upstream's {@code ItemBlockMeta} tooltip, {@code tile.tconstruct.brownstone.tooltip}. */
    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.forgeweave.brownstone").withStyle(ChatFormatting.GRAY));
    }

    static void boost(Entity entity) {
        double boost = entity.isInWater() ? WATER_BOOST : LAND_BOOST;
        entity.setDeltaMovement(entity.getDeltaMovement().multiply(boost, 1.0, boost));
    }
}
