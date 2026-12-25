package dev.gkissel.forgeweave.jade;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;

import snownee.jade.api.BlockAccessor;
import snownee.jade.api.IBlockComponentProvider;
import snownee.jade.api.IServerDataProvider;
import snownee.jade.api.ITooltip;
import snownee.jade.api.JadeIds;
import snownee.jade.api.config.IPluginConfig;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.block.CasterPartBlockEntity;
import dev.gkissel.forgeweave.caster.CasterOverlay;
import dev.gkissel.forgeweave.config.ForgeweaveConfig;

/** What a Caster is doing, or why it isn't, and how many a Hub serves (issue #986). The lines come from {@link CasterOverlay}. */
public final class CasterProvider implements IBlockComponentProvider {
    public static final CasterProvider INSTANCE = new CasterProvider();

    private static final Identifier UID = Identifier.fromNamespaceAndPath(Forgeweave.MODID, "seared_caster");

    private CasterProvider() {}

    @Override
    public Identifier getUid() {
        return UID;
    }

    /** After Jade's own item and fluid lines, which sit at 1000, so there is something to take out. */
    @Override
    public int getDefaultPriority() {
        return 1100;
    }

    @Override
    public void appendTooltip(ITooltip tooltip, BlockAccessor accessor, IPluginConfig config) {
        if (ForgeweaveConfig.enabled(ForgeweaveConfig.OVERLAYS)) {
            // Jade would list the raw ore waiting inside and an empty tank under what the Caster is doing.
            tooltip.remove(JadeIds.UNIVERSAL_ITEM_STORAGE);
            tooltip.remove(JadeIds.UNIVERSAL_FLUID_STORAGE);
            CasterOverlay.read(accessor.getServerData(), accessor.getLevel().registryAccess()).forEach(tooltip::add);
        }
    }

    /** The server half, apart from the tooltip for the reason {@link DryingRackProvider.Data} gives. */
    public static final class Data implements IServerDataProvider<BlockAccessor> {
        public static final Data INSTANCE = new Data();

        private Data() {}

        @Override
        public Identifier getUid() {
            return UID;
        }

        @Override
        public void appendServerData(CompoundTag data, BlockAccessor accessor) {
            // #968 (D-M8-5): compat.overlays off means this provider answers nothing.
            if (ForgeweaveConfig.enabled(ForgeweaveConfig.OVERLAYS)
                    && accessor.getBlockEntity() instanceof CasterPartBlockEntity part) {
                CasterOverlay.write(data, part, accessor.getLevel().registryAccess());
            }
        }
    }
}
