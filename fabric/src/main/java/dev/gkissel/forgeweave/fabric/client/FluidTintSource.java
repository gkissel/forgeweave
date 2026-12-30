package dev.gkissel.forgeweave.fabric.client;

import net.minecraft.client.color.block.BlockTintSource;
import net.minecraft.world.level.block.state.BlockState;

import dev.gkissel.forgeweave.fabric.transfer.FluidStack;

/** The color of a fluid, in the world and in a tank. */
public interface FluidTintSource extends BlockTintSource {
    int colorAsStack(FluidStack stack);

    /** Added to {@code FluidModel}. */
    interface Model {
        /** The model's tint, where a fluid that is not ours answers with the color it has as a block. */
        default FluidTintSource fluidTintSource() {
            BlockTintSource tint = ((net.minecraft.client.renderer.block.FluidModel) (Object) this).tintSource();
            if (tint == null || tint instanceof FluidTintSource) {
                return (FluidTintSource) tint;
            }
            return new FluidTintSource() {
                @Override
                public int colorAsStack(FluidStack stack) {
                    return tint.color(stack.getFluid().defaultFluidState().createLegacyBlock());
                }

                @Override
                public int color(BlockState state) {
                    return tint.color(state);
                }
            };
        }
    }
}
