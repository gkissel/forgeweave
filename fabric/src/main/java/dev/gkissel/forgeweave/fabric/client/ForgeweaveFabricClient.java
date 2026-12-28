package dev.gkissel.forgeweave.fabric.client;

import dev.gkissel.forgeweave.fabric.client.model.MaskedFluidItemModel;
import net.fabricmc.api.ClientModInitializer;
import net.minecraft.client.renderer.item.ItemModels;

import dev.gkissel.forgeweave.fabric.platform.ClientLoading;

/** The client half of the Fabric entry point. */
public final class ForgeweaveFabricClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        ClientLoading.run();
        ItemModels.ID_MAPPER.put(MaskedFluidItemModel.ID, MaskedFluidItemModel.Unbaked.MAP_CODEC);
    }
}
