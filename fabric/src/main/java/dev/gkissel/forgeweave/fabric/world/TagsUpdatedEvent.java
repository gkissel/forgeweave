package dev.gkissel.forgeweave.fabric.world;

import net.minecraft.core.RegistryAccess;

import dev.gkissel.forgeweave.fabric.event.Event;

/** The tags and the datapack registries are loaded, on a server or from one. */
public final class TagsUpdatedEvent extends Event {
    private final RegistryAccess registries;

    public TagsUpdatedEvent(RegistryAccess registries) {
        this.registries = registries;
    }

    public RegistryAccess getRegistries() {
        return registries;
    }
}
