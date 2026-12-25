package dev.gkissel.forgeweave.jade;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;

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
public final class CasterProvider implements IBlockComponentProvider, IServerDataProvider<BlockAccessor> {
    public static final CasterProvider INSTANCE = new CasterProvider();

    private static final ResourceLocation UID = ResourceLocation.fromNamespaceAndPath(Forgeweave.MODID, "seared_caster");

    private CasterProvider() {}

    @Override
    public ResourceLocation getUid() {
        return UID;
    }

    /** After Jade's own item and fluid lines, which sit at 1000, so there is something to take out. */
    @Override
    public int getDefaultPriority() {
        return 1100;
    }

    @Override
    public void appendServerData(CompoundTag data, BlockAccessor accessor) {
        // #968 (D-M8-5): compat.overlays off means this provider answers nothing.
        if (ForgeweaveConfig.enabled(ForgeweaveConfig.OVERLAYS)
                && accessor.getBlockEntity() instanceof CasterPartBlockEntity part) {
            CasterOverlay.write(data, part, accessor.getLevel().registryAccess());
        }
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
}
