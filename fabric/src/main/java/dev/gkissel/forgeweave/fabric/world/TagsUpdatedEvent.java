package dev.gkissel.forgeweave.fabric.world;

import net.minecraft.core.RegistryAccess;

import dev.gkissel.forgeweave.fabric.event.Event;

/** The tags and the datapack registries are loaded, on a server or from one. */
public class TagsUpdatedEvent extends Event {
    private final RegistryAccess registries;

    public TagsUpdatedEvent(RegistryAccess registries) {
        this.registries = registries;
    }

    public RegistryAccess getRegistries() {
        return registries;
    }

    /** The server's own, after it started or reloaded its datapacks. */
    public static final class ServerDataLoad extends TagsUpdatedEvent {
        public ServerDataLoad(RegistryAccess registries) {
            super(registries);
        }
    }

    /** What a client got from its server. */
    public static final class ClientPacketReceived extends TagsUpdatedEvent {
        public ClientPacketReceived(RegistryAccess registries) {
            super(registries);
        }
    }
}
