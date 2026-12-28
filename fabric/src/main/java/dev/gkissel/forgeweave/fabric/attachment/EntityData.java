package dev.gkissel.forgeweave.fabric.attachment;

import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;

import com.mojang.logging.LogUtils;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.RegistryOps;

import org.slf4j.Logger;

import net.minecraft.resources.ResourceLocation;

/**
 * What an entity carries for us: loose tags and typed attachments. Both save under NeoForge's keys, so a
 * world opens on either loader with nothing lost.
 */
public final class EntityData {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final String TAGS_KEY = "NeoForgeData";
    private static final String ATTACHMENTS_KEY = "neoforge:attachments";
    /** The part of a player's tags that survives death. */
    public static final String PERSISTED_KEY = "PlayerPersisted";

    private static final Map<ResourceLocation, AttachmentType<?>> TYPES = new HashMap<>();

    CompoundTag tags = new CompoundTag();
    final Map<AttachmentType<?>, Object> attachments = new IdentityHashMap<>();

    /** Lets data of this type be saved. */
    public static void register(ResourceLocation id, AttachmentType<?> type) {
        TYPES.put(id, type);
    }

    public void save(CompoundTag output, HolderLookup.Provider registries) {
        if (!tags.isEmpty()) {
            output.put(TAGS_KEY, tags.copy());
        }
        CompoundTag saved = new CompoundTag();
        if (!attachments.isEmpty()) {
            RegistryOps<Tag> format = registries.createSerializationContext(NbtOps.INSTANCE);
            TYPES.forEach((id, type) -> save(saved, format, id, type));
        }
        if (!saved.isEmpty()) {
            output.put(ATTACHMENTS_KEY, saved);
        }
    }

    @SuppressWarnings("unchecked")
    private <T> void save(CompoundTag output, RegistryOps<Tag> format, ResourceLocation id, AttachmentType<T> type) {
        T value = (T) attachments.get(type);
        if (value != null && type.codec != null && type.shouldSave.test(value)) {
            output.put(id.toString(), type.codec.encodeStart(format, value).getOrThrow());
        }
    }

    public void load(CompoundTag input, HolderLookup.Provider registries) {
        tags = input.getCompound(TAGS_KEY).copy();
        attachments.clear();
        CompoundTag saved = input.getCompound(ATTACHMENTS_KEY);
        RegistryOps<Tag> format = registries.createSerializationContext(NbtOps.INSTANCE);
        TYPES.forEach((id, type) -> {
            if (type.codec != null && saved.contains(id.toString())) {
                type.codec.parse(format, saved.get(id.toString()))
                        .resultOrPartial(problem -> LOGGER.error("Cannot read {} of an entity: {}", id, problem))
                        .ifPresent(value -> attachments.put(type, value));
            }
        });
    }

    /** Takes over what a player keeps in a new body: everything after the End, a part after death. */
    public void copyFrom(EntityData old, boolean died) {
        if (died) {
            if (old.tags.contains(PERSISTED_KEY)) {
                tags.put(PERSISTED_KEY, old.tags.getCompound(PERSISTED_KEY).copy());
            }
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
