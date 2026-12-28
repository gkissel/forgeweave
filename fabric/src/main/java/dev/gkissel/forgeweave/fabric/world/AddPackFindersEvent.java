package dev.gkissel.forgeweave.fabric.world;

import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.fabricmc.fabric.api.resource.ResourcePackActivationType;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackSource;

import dev.gkissel.forgeweave.fabric.event.Event;

/** Asks for the packs that come inside the jar. */
public final class AddPackFindersEvent extends Event {
    /** Fabric only takes packs from {@code resourcepacks/}, by the last part of their path. */
    public void addPackFinders(ResourceLocation pack, PackType type, Component title, PackSource source, boolean required,
            Pack.Position position) {
        String path = pack.getPath();
        if (path.startsWith("resourcepacks/")) {
            ResourceManagerHelper.registerBuiltinResourcePack(pack.withPath(path.substring("resourcepacks/".length())),
                    FabricLoader.getInstance().getModContainer(pack.getNamespace()).orElseThrow(), title,
                    required ? ResourcePackActivationType.ALWAYS_ENABLED : ResourcePackActivationType.NORMAL);
        }
    }
}
