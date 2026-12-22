package dev.gkissel.forgeweave.wthit;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;

import mcp.mobius.waila.api.IBlockAccessor;
import mcp.mobius.waila.api.IBlockComponentProvider;
import mcp.mobius.waila.api.IDataProvider;
import mcp.mobius.waila.api.IDataWriter;
import mcp.mobius.waila.api.IPluginConfig;
import mcp.mobius.waila.api.IServerAccessor;
import mcp.mobius.waila.api.ITooltip;

import dev.gkissel.forgeweave.block.DryingRackBlockEntity;
import dev.gkissel.forgeweave.config.ForgeweaveConfig;

/**
 * The Drying Rack's item and drying percentage, WTHIT's side of
 * {@code dev.gkissel.forgeweave.jade.DryingRackProvider}; see that class for why the percentage
 * comes through the overlay's server data.
 */
public final class DryingRackProvider implements IBlockComponentProvider, IDataProvider<DryingRackBlockEntity> {
    public static final DryingRackProvider INSTANCE = new DryingRackProvider();

    private static final String TAG_PERCENT = "forgeweave_drying_percent";

    private DryingRackProvider() {}

    @Override
    public void appendData(IDataWriter data, IServerAccessor<DryingRackBlockEntity> accessor, IPluginConfig config) {
        if (!ForgeweaveConfig.enabled(ForgeweaveConfig.OVERLAYS)) {
            return;
        }
        int percent = accessor.getTarget().dryingPercent();
        if (percent >= 0) {
            data.raw().putInt(TAG_PERCENT, percent);
        }
    }

    @Override
    public void appendBody(ITooltip tooltip, IBlockAccessor accessor, IPluginConfig config) {
        if (!ForgeweaveConfig.enabled(ForgeweaveConfig.OVERLAYS)
                || !(accessor.getBlockEntity() instanceof DryingRackBlockEntity rack)) {
            return;
        }
        CompoundTag data = accessor.getData().raw();
        if (!rack.input().isEmpty() && data.contains(TAG_PERCENT)) {
            tooltip.addLine(Component.translatable("waila.forgeweave.drying_rack.drying",
                    rack.input().getHoverName(), data.getIntOr(TAG_PERCENT, 0) + "%"));
        } else if (!rack.output().isEmpty()) {
            tooltip.addLine(Component.translatable("waila.forgeweave.drying_rack.holding", rack.output().getHoverName()));
        }
    }
}
