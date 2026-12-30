package dev.gkissel.forgeweave.fabric.client.model;

import net.minecraft.client.color.item.ItemColor;
import net.minecraft.world.item.ItemStack;

import dev.gkissel.forgeweave.fabric.client.IClientFluidTypeExtensions;
import dev.gkissel.forgeweave.fabric.transfer.FluidUtil;

/** What shared code asks of buckets that show their fluid. {@link MaskedFluidItemModel} draws them. */
public final class DynamicFluidContainerModel {
    /** Colors the fluid, which is the second layer. */
    public static final class Colors implements ItemColor {
        @Override
        public int getColor(ItemStack stack, int tintIndex) {
            return tintIndex != 1 ? -1 : FluidUtil.getFluidContained(stack)
                    .map(fluid -> IClientFluidTypeExtensions.of(fluid.getFluid()).getTintColor(fluid)).orElse(-1);
        }
    }

    private DynamicFluidContainerModel() {}
}
