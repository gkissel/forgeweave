package dev.gkissel.forgeweave.compat.rs2;

import com.refinedmods.refinedstorage.common.api.RefinedStorageApi;
import com.refinedmods.refinedstorage.fabric.api.RefinedStoragePlugin;

/** Refined Storage calls this when its API is ready, which on Fabric can be before or after we start. */
public final class Rs2Plugin implements RefinedStoragePlugin {
    @Override
    public void onApiAvailable(RefinedStorageApi api) {
        CasterPatternSink.register();
    }
}
