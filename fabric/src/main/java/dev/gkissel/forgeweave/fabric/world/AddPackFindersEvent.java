package dev.gkissel.forgeweave.fabric.world;

import net.fabricmc.fabric.api.resource.v1.ResourceLoader;
import net.fabricmc.fabric.api.resource.v1.pack.PackActivationType;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackSource;

import dev.gkissel.forgeweave.fabric.event.Event;

/** Asks for the packs that come inside the jar. */
public final class AddPackFindersEvent extends Event {
    /** Fabric only takes packs from {@code resourcepacks/}, by the last part of their path. */
    public void addPackFinders(Identifier pack, PackType type, Component title, PackSource source, boolean required,
            Pack.Position position) {
        String path = pack.getPath();
        if (path.startsWith("resourcepacks/")) {
            ResourceLoader.registerBuiltinPack(pack.withPath(path.substring("resourcepacks/".length())),
                    FabricLoader.getInstance().getModContainer(pack.getNamespace()).orElseThrow(), title,
                    required ? PackActivationType.ALWAYS_ENABLED : PackActivationType.NORMAL);
        }
    }
}
