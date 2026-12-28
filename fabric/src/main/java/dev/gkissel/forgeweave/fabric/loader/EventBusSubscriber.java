package dev.gkissel.forgeweave.fabric.loader;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** Marks a class whose {@link SubscribeEvent} methods hear events. {@code Subscribers} lists them all. */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
public @interface EventBusSubscriber {
    Dist[] value() default {Dist.CLIENT, Dist.DEDICATED_SERVER};

    /** NeoForge's two buses. Here there is one. */
    enum Bus {
        GAME,
        MOD
    }

    Bus bus() default Bus.GAME;

    String modid() default "";
}
