package dev.gkissel.forgeweave.wthit;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import net.neoforged.neoforge.fluids.FluidStack;

import mcp.mobius.waila.api.IBlockAccessor;
import mcp.mobius.waila.api.IBlockComponentProvider;
import mcp.mobius.waila.api.IPluginConfig;
import mcp.mobius.waila.api.ITooltip;

import dev.gkissel.forgeweave.block.SmelteryControllerBlockEntity;
import dev.gkissel.forgeweave.config.ForgeweaveConfig; // #968

/**
 * Issue #720: the smeltery controller's molten contents while the player holds shift, WTHIT's side
 * of {@code dev.gkissel.forgeweave.jade.SmelteryFluidComponentProvider} -- see that class's javadoc
 * for why this reads the tank straight off the client-side block entity rather than syncing its own
 * data.
 */
public final class SmelteryFluidComponentProvider implements IBlockComponentProvider {
    public static final SmelteryFluidComponentProvider INSTANCE = new SmelteryFluidComponentProvider();

    private SmelteryFluidComponentProvider() {}

    @Override
    public void appendBody(ITooltip tooltip, IBlockAccessor accessor, IPluginConfig config) {
        // #968 (D-M8-5): compat.overlays off means this provider answers nothing, so the
        // overlay still works and simply carries no Forgeweave line.
        if (!ForgeweaveConfig.enabled(ForgeweaveConfig.OVERLAYS)) {
            return;
        }
        if (!(accessor.getBlockEntity() instanceof SmelteryControllerBlockEntity smeltery)) {
            return;
        }
        if (smeltery.core().meltSpeed() != 1.0D) {
            tooltip.addLine(Component.translatable("waila.forgeweave.smeltery.melt_speed", smeltery.core().meltSpeedText()));
        }
        if (!Minecraft.getInstance().hasShiftDown()) {
            if (!smeltery.tank().fluids().isEmpty()) {
                tooltip.addLine(Component.translatable("tooltip.forgeweave.hold_shift"));
            }
            return;
        }
        for (FluidStack fluid : smeltery.tank().fluids()) {
            tooltip.addLine(Component.translatable("waila.forgeweave.smeltery.fluid", fluid.getHoverName(), fluid.getAmount() + " mb"));
        }
    }
}
