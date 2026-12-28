package dev.gkissel.forgeweave.fabric.client;

import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import dev.gkissel.forgeweave.fabric.loader.ModContainer;

/**
 * The config screen. NeoForge draws one from the config files; Fabric has none, so for now this only closes
 * itself, and the files are edited by hand.
 */
public final class ConfigurationScreen extends Screen {
    private final Screen parent;

    public ConfigurationScreen(ModContainer container, Screen parent) {
        super(Component.empty());
        this.parent = parent;
    }

    @Override
    protected void init() {
        minecraft.gui.setScreen(parent);
    }
}
