package dev.gkissel.forgeweave.block;

import java.util.List;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

import dev.gkissel.forgeweave.Forgeweave;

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
@EventBusSubscriber(modid = Forgeweave.MODID)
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

    /**
     * Upstream's {@code ItemBlockMeta} tooltip, {@code tile.tconstruct.brownstone.tooltip}. 1.21.5
     * dropped {@code Block#appendHoverText}, so it comes from the tooltip event, as {@link
     * SlimeSaplingBlock}'s does.
     */
    @SubscribeEvent
    public static void onItemTooltip(ItemTooltipEvent event) {
        if (event.getItemStack().getItem() instanceof BlockItem item && item.getBlock() instanceof BrownstoneBlock) {
            List<Component> tooltip = event.getToolTip();
            tooltip.add(Math.min(1, tooltip.size()),
                    Component.translatable("tooltip.forgeweave.brownstone").withStyle(ChatFormatting.GRAY));
        }
    }

    static void boost(Entity entity) {
        double boost = entity.isInWater() ? WATER_BOOST : LAND_BOOST;
        entity.setDeltaMovement(entity.getDeltaMovement().multiply(boost, 1.0, boost));
    }
}
