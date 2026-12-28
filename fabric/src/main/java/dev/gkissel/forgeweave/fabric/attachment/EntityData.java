package dev.gkissel.forgeweave.fabric.attachment;

import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/**
 * What an entity carries for us: loose tags and typed attachments. Both save under NeoForge's keys, so a
 * world opens on either loader with nothing lost.
 */
public final class EntityData {
    private static final String TAGS_KEY = "NeoForgeData";
    private static final String ATTACHMENTS_KEY = "neoforge:attachments";
    /** The part of a player's tags that survives death. */
    public static final String PERSISTED_KEY = "PlayerPersisted";

    private static final Map<Identifier, AttachmentType<?>> TYPES = new HashMap<>();

    CompoundTag tags = new CompoundTag();
    final Map<AttachmentType<?>, Object> attachments = new IdentityHashMap<>();

    /** Lets data of this type be saved. */
    public static void register(Identifier id, AttachmentType<?> type) {
        TYPES.put(id, type);
    }

    public void save(ValueOutput output) {
        if (!tags.isEmpty()) {
            output.store(TAGS_KEY, CompoundTag.CODEC, tags);
        }
        if (!attachments.isEmpty()) {
            ValueOutput saved = output.child(ATTACHMENTS_KEY);
            TYPES.forEach((id, type) -> save(saved, id, type));
            if (saved.isEmpty()) {
                output.discard(ATTACHMENTS_KEY);
            }
        }
    }

    @SuppressWarnings("unchecked")
    private <T> void save(ValueOutput output, Identifier id, AttachmentType<T> type) {
        T value = (T) attachments.get(type);
        if (value != null && type.codec != null && type.shouldSave.test(value)) {
            output.store(id.toString(), type.codec.codec(), value);
        }
    }

    public void load(ValueInput input) {
        tags = input.read(TAGS_KEY, CompoundTag.CODEC).orElseGet(CompoundTag::new);
        attachments.clear();
        input.child(ATTACHMENTS_KEY).ifPresent(saved -> TYPES.forEach((id, type) -> {
            if (type.codec != null) {
                saved.read(id.toString(), type.codec.codec()).ifPresent(value -> attachments.put(type, value));
            }
        }));
    }

    /** Takes over what a player keeps in a new body: everything after the End, a part after death. */
    public void copyFrom(EntityData old, boolean died) {
        if (died) {
            old.tags.getCompound(PERSISTED_KEY).ifPresent(kept -> tags.put(PERSISTED_KEY, kept.copy()));
        } else {
            tags = old.tags.copy();
            attachments.putAll(old.attachments);
        }
    }

    /** Implemented on every entity by a mixin. */
    public interface Holder {
        EntityData forgeweave$data();
    }
}
