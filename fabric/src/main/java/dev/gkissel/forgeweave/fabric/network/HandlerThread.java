package dev.gkissel.forgeweave.fabric.network;

/** The thread a handler asks for. Fabric decides that by the phase the payload belongs to. */
public enum HandlerThread {
    MAIN,
    NETWORK
}
