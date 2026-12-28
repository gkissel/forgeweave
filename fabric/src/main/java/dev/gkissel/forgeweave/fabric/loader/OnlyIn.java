package dev.gkissel.forgeweave.fabric.loader;

/** Says a class is only for one side. Fabric does not strip classes, so here it is a note. */
public @interface OnlyIn {
    Dist value();
}
