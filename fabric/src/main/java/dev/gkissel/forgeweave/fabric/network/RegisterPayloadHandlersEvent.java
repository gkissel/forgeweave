package dev.gkissel.forgeweave.fabric.network;

import dev.gkissel.forgeweave.fabric.event.Event;

/** Asks for every payload. */
public final class RegisterPayloadHandlersEvent extends Event {
    public PayloadRegistrar registrar(String version) {
        return new PayloadRegistrar();
    }
}
