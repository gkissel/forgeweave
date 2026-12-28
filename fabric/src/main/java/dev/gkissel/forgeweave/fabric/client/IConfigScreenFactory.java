package dev.gkissel.forgeweave.fabric.client;

import net.minecraft.client.gui.screens.Screen;

import dev.gkissel.forgeweave.fabric.loader.ModContainer;

/** Makes a mod's config screen. */
@FunctionalInterface
public interface IConfigScreenFactory {
    Screen createScreen(ModContainer container, Screen parent);
}
