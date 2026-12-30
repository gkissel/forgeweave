package dev.gkissel.forgeweave.fabric.attachment;

import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/** Something that saves itself under a key of its owner's. */
public interface ValueIOSerializable {
    void serialize(ValueOutput output);

    void deserialize(ValueInput input);

    /** Added to {@code ValueOutput}. */
    interface Output {
        default void putChild(String name, ValueIOSerializable child) {
            child.serialize(((ValueOutput) this).child(name));
        }
    }

    /** Added to {@code ValueInput}. */
    interface Input {
        default void readChild(String name, ValueIOSerializable child) {
            ((ValueInput) this).child(name).ifPresent(child::deserialize);
        }
    }
}
