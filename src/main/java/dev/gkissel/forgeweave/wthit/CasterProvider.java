package dev.gkissel.forgeweave.wthit;

import mcp.mobius.waila.api.IBlockAccessor;
import mcp.mobius.waila.api.IBlockComponentProvider;
import mcp.mobius.waila.api.IDataProvider;
import mcp.mobius.waila.api.IDataWriter;
import mcp.mobius.waila.api.IPluginConfig;
import mcp.mobius.waila.api.IServerAccessor;
import mcp.mobius.waila.api.ITooltip;
import mcp.mobius.waila.api.data.FluidData;
import mcp.mobius.waila.api.data.ItemData;

import dev.gkissel.forgeweave.block.SearedCasterBlockEntity;
import dev.gkissel.forgeweave.caster.CasterOverlay;
import dev.gkissel.forgeweave.config.ForgeweaveConfig;

/** WTHIT's side of {@code dev.gkissel.forgeweave.jade.CasterProvider} (issue #986). */
public final class CasterProvider implements IBlockComponentProvider, IDataProvider<SearedCasterBlockEntity> {
    public static final CasterProvider INSTANCE = new CasterProvider();

    private CasterProvider() {}

    @Override
    public void appendData(IDataWriter data, IServerAccessor<SearedCasterBlockEntity> accessor, IPluginConfig config) {
        // #968 (D-M8-5): compat.overlays off means this provider answers nothing.
        if (ForgeweaveConfig.enabled(ForgeweaveConfig.OVERLAYS)) {
            // WTHIT would list the raw ore waiting inside and an empty tank under what the Caster is doing.
            data.blockAll(ItemData.TYPE);
            data.blockAll(FluidData.TYPE);
            CasterOverlay.write(data.raw(), accessor.getTarget(), accessor.getWorld().registryAccess());
        }
    }

    @Override
    public void appendBody(ITooltip tooltip, IBlockAccessor accessor, IPluginConfig config) {
        if (ForgeweaveConfig.enabled(ForgeweaveConfig.OVERLAYS)) {
            CasterOverlay.read(accessor.getData().raw(), accessor.getWorld().registryAccess()).forEach(tooltip::addLine);
        }
    }
}
