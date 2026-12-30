package dev.gkissel.forgeweave.fabric.client;

import com.terraformersmc.modmenu.api.ConfigScreenFactory;
import com.terraformersmc.modmenu.api.ModMenuApi;

import dev.gkissel.forgeweave.fabric.loader.ModContainer;
import dev.gkissel.forgeweave.fabric.loader.ModList;

/** Gives Mod Menu the config screen. Only Mod Menu loads this class. */
public final class ModMenuEntry implements ModMenuApi {
    @Override
    public ConfigScreenFactory<?> getModConfigScreenFactory() {
        ModContainer forgeweave = ModList.get().forgeweave();
        return parent -> forgeweave.getCustomExtension(IConfigScreenFactory.class).orElseThrow()
                .createScreen(forgeweave, parent);
    }
}
