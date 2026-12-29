package dev.gkissel.forgeweave.fabric.gametest.support;

import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** NeoForge's screen for a mod that failed to load. Fabric stops the game instead, so this never opens. */
public abstract class LoadingErrorScreen extends Screen {
    private LoadingErrorScreen() {
        super(Component.empty());
    }
}
