package dev.gkissel.forgeweave.fabric.client.model;

import com.google.gson.JsonDeserializationContext;
import com.google.gson.JsonObject;

/** Reads the part of a model file that is not the game's. */
@FunctionalInterface
public interface IGeometryLoader<T extends IUnbakedGeometry<T>> {
    T read(JsonObject json, JsonDeserializationContext context);
}
