package dev.gkissel.forgeweave.fabric.loader;

import dev.gkissel.forgeweave.fabric.event.Event;

/** The steps of mod loading shared code listens for. */
public abstract class ModLifecycleEvent extends Event {
    /** Runs {@code work}. NeoForge sets mods up in parallel and defers this; Fabric does not. */
    public void enqueueWork(Runnable work) {
        work.run();
    }

    /** Every mod's content is registered. */
    public static final class FMLCommonSetupEvent extends ModLifecycleEvent {}

    /** The same moment, on a client. */
    public static final class FMLClientSetupEvent extends ModLifecycleEvent {}

    /** Mods may message each other. No mod Forgeweave messages is on Fabric. */
    public static final class InterModEnqueueEvent extends ModLifecycleEvent {}
}
