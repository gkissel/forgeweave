package dev.gkissel.forgeweave.fabric.gametest.support;

import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;

/** Whether the name of the class is part of the name of the structure. In our tests it never is. */
@Retention(RetentionPolicy.RUNTIME)
public @interface PrefixGameTestTemplate {
    boolean value() default true;
}
