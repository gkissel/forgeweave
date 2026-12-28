package dev.gkissel.forgeweave.data;

import dev.gkissel.forgeweave.fabric.event.Event;

/** Stands in for the root project's datagen, which runs on NeoForge only. Nothing posts this event. */
public final class ForgeweaveDataGenerators {
    /** Never happens. */
    public static final class Never extends Event {}

    public static void gatherData(Never event) {}

    public static void gatherRegistries(Never event) {}

    private ForgeweaveDataGenerators() {}
}
