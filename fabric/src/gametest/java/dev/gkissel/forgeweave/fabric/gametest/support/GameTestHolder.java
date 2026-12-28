package dev.gkissel.forgeweave.fabric.gametest.support;

import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;

/** Marks a class of GameTests and names the mod they and their structures belong to. */
@Retention(RetentionPolicy.RUNTIME)
public @interface GameTestHolder {
    String value();
}
