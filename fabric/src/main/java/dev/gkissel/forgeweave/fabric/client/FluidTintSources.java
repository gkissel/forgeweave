package dev.gkissel.forgeweave.fabric.client;

import net.minecraft.world.level.block.state.BlockState;

import dev.gkissel.forgeweave.fabric.transfer.FluidStack;

/** Ready-made fluid colors. */
public final class FluidTintSources {
    public static FluidTintSource constant(int color) {
        return new FluidTintSource() {
            @Override
            public int colorAsStack(FluidStack stack) {
                return color;
            }

            @Override
            public int color(BlockState state) {
                return color;
            }
        };
    }

    private FluidTintSources() {}
}
