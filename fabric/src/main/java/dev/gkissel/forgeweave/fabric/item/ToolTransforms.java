package dev.gkissel.forgeweave.fabric.item;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.HoeItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

import javax.annotation.Nullable;

/** What vanilla's tools turn blocks into, from the lists the tools themselves use. Fabric API adds other mods' blocks to those. */
final class ToolTransforms {
    @Nullable
    static BlockState result(BlockState state, UseOnContext context, ItemAbility ability, boolean simulate) {
        Level level = context.getLevel();
        BlockPos pos = context.getClickedPos();
        if (ability == ItemAbilities.AXE_STRIP) {
            Block stripped = net.minecraft.world.item.AxeItem.STRIPPABLES.get(state.getBlock());
            return stripped == null ? null : stripped.withPropertiesOf(state);
        }
        if (ability == ItemAbilities.AXE_SCRAPE) {
            return net.minecraft.world.level.block.WeatheringCopper.getPrevious(state).orElse(null);
        }
        if (ability == ItemAbilities.AXE_WAX_OFF) {
            Block bare = net.minecraft.world.item.HoneycombItem.WAX_OFF_BY_BLOCK.get().get(state.getBlock());
            return bare == null ? null : bare.withPropertiesOf(state);
        }
        if (ability == ItemAbilities.SHOVEL_FLATTEN) {
            return net.minecraft.world.item.ShovelItem.FLATTENABLES.get(state.getBlock());
        }
        if (ability == ItemAbilities.SHOVEL_DOUSE) {
            if (!(state.getBlock() instanceof net.minecraft.world.level.block.CampfireBlock) || !state.getValue(net.minecraft.world.level.block.CampfireBlock.LIT)) {
                return null;
            }
            if (!simulate) {
                net.minecraft.world.level.block.CampfireBlock.dowse(context.getPlayer(), level, pos, state);
            }
            return state.setValue(net.minecraft.world.level.block.CampfireBlock.LIT, false);
        }
        if (ability == ItemAbilities.HOE_TILL) {
            // Vanilla's hoe does not till from below. A tool that asks here may, as on NeoForge.
            UseOnContext fromAbove = new UseOnContext(level, context.getPlayer(), context.getHand(), context.getItemInHand(),
                    new BlockHitResult(context.getClickLocation(), Direction.UP, pos, context.isInside())) {};
            var tillable = HoeItem.TILLABLES.get(state.getBlock());
            if (tillable == null || !tillable.getFirst().test(fromAbove) || !(tillable.getSecond() instanceof Tilling tilling)) {
                return null;
            }
            if (!simulate && !level.isClientSide && tilling.drop() != null) {
                Block.popResourceFromFace(level, pos, context.getClickedFace(), new ItemStack(tilling.drop()));
            }
            return tilling.result();
        }
        return null;
    }

    private ToolTransforms() {}
}
