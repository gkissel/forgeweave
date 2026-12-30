package dev.gkissel.forgeweave.fabric.world;

import net.minecraft.core.RegistryAccess;

import dev.gkissel.forgeweave.fabric.event.Event;
/** The tags and the datapack registries are loaded, on a server or from one. */
public final class TagsUpdatedEvent extends Event {
    /** Who has them now. */
    public enum UpdateCause {
        /** The server's own, after it started or reloaded its datapacks. */
        SERVER_DATA_LOAD,
        /** What a client got from its server. */
        CLIENT_PACKET_RECEIVED
    }

    private final RegistryAccess registries;
    private final UpdateCause cause;

    public TagsUpdatedEvent(RegistryAccess registries, UpdateCause cause) {
        this.registries = registries;
        this.cause = cause;
    }

    public RegistryAccess getRegistryAccess() {
        return registries;
    }

    public UpdateCause getUpdateCause() {
        return cause;
    }
}
