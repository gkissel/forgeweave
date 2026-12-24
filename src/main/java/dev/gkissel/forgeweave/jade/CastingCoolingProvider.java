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
import dev.gkissel.forgeweave.block.CastingBlockEntity;
import dev.gkissel.forgeweave.config.ForgeweaveConfig; // #968

/**
 * Issue #720: the casting table/basin's cooling progress as a percentage. {@link CastingBlockEntity}
 * tracks the wall-clock cooldown itself (server-only, since it reads {@code Level#getGameTime()}),
 * so this reads it through Jade's own {@link IServerDataProvider} sync -- the ticket's preferred
 * transport over piggybacking the block entity's existing network sync, which only fires on a
 * content change and would leave the percentage frozen between pours.
 */
public final class CastingCoolingProvider implements IBlockComponentProvider {
    public static final CastingCoolingProvider INSTANCE = new CastingCoolingProvider();

    private static final Identifier UID = Identifier.fromNamespaceAndPath(Forgeweave.MODID, "casting_cooling");
    private static final String TAG_PERCENT = "percent";

    private CastingCoolingProvider() {}

    @Override
    public Identifier getUid() {
        return UID;
    }

    @Override
    public void appendTooltip(ITooltip tooltip, BlockAccessor accessor, IPluginConfig config) {
        // #968 (D-M8-5): compat.overlays off means this provider answers nothing, so the
        // overlay still works and simply carries no Forgeweave line.
        if (!ForgeweaveConfig.enabled(ForgeweaveConfig.OVERLAYS)) {
            return;
        }
        int percent = accessor.getServerData().getIntOr(TAG_PERCENT, 0);
        if (percent > 0) {
            tooltip.add(Component.translatable("waila.forgeweave.casting.cooling", percent + "%"));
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
            // #968 (D-M8-5): compat.overlays off means this provider answers nothing, so the
            // overlay still works and simply carries no Forgeweave line.
            if (!ForgeweaveConfig.enabled(ForgeweaveConfig.OVERLAYS)) {
                return;
            }
            if (accessor.getBlockEntity() instanceof CastingBlockEntity casting) {
                data.putInt(TAG_PERCENT, casting.coolingPercent());
            }
        }
    }
}
