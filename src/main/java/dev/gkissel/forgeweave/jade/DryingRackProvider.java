package dev.gkissel.forgeweave.jade;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

import snownee.jade.api.BlockAccessor;
import snownee.jade.api.IBlockComponentProvider;
import snownee.jade.api.IServerDataProvider;
import snownee.jade.api.ITooltip;
import snownee.jade.api.config.IPluginConfig;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.block.DryingRackBlockEntity;
import dev.gkissel.forgeweave.config.ForgeweaveConfig;

/**
 * The Drying Rack's item and its drying progress as a percentage. The timer only reaches the client
 * when the rack's contents change, so the percentage comes through Jade's server data, the same way
 * {@link CastingCoolingProvider} sends the casting cooldown. The item itself is already on the client.
 */
public final class DryingRackProvider implements IBlockComponentProvider {
    public static final DryingRackProvider INSTANCE = new DryingRackProvider();

    private static final Identifier UID = Identifier.fromNamespaceAndPath(Forgeweave.MODID, "drying_rack");
    private static final String TAG_PERCENT = "percent";

    private DryingRackProvider() {}

    @Override
    public Identifier getUid() {
        return UID;
    }

    @Override
    public void appendTooltip(ITooltip tooltip, BlockAccessor accessor, IPluginConfig config) {
        if (!ForgeweaveConfig.enabled(ForgeweaveConfig.OVERLAYS)
                || !(accessor.getBlockEntity() instanceof DryingRackBlockEntity rack)) {
            return;
        }
        CompoundTag data = accessor.getServerData();
        if (!rack.input().isEmpty() && data.contains(TAG_PERCENT)) {
            tooltip.add(Component.translatable("waila.forgeweave.drying_rack.drying",
                    rack.input().getHoverName(), data.getIntOr(TAG_PERCENT, 0) + "%"));
        } else if (!rack.output().isEmpty()) {
            tooltip.add(Component.translatable("waila.forgeweave.drying_rack.holding", rack.output().getHoverName()));
        }
    }

    /**
     * The server half. Since Minecraft 1.21.6 Jade refuses a data provider that also draws the tooltip,
     * and one refusal drops the mod's whole plugin on the client.
     */
    public static final class Data implements IServerDataProvider<BlockAccessor> {
        public static final Data INSTANCE = new Data();

        private Data() {}

        @Override
        public Identifier getUid() {
            return UID;
        }

        @Override
        public void appendServerData(CompoundTag data, BlockAccessor accessor) {
            if (!ForgeweaveConfig.enabled(ForgeweaveConfig.OVERLAYS)) {
                return;
            }
            if (accessor.getBlockEntity() instanceof DryingRackBlockEntity rack && rack.dryingPercent() >= 0) {
                data.putInt(TAG_PERCENT, rack.dryingPercent());
            }
        }
    }
}
