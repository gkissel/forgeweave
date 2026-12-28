package dev.gkissel.forgeweave.fabric.attachment;

import java.util.Optional;
import java.util.function.Supplier;

import net.minecraft.nbt.CompoundTag;

/** Added to {@code Entity}: how shared code reads and writes {@link EntityData}. */
public interface EntityDataAccess {
    private EntityData data() {
        return ((EntityData.Holder) this).forgeweave$data();
    }

    default CompoundTag getPersistentData() {
        return data().tags;
    }

    @SuppressWarnings("unchecked")
    default <T> T getData(AttachmentType<T> type) {
        return (T) data().attachments.computeIfAbsent(type, key -> type.initial.get());
    }

    default <T> T getData(Supplier<AttachmentType<T>> type) {
        return getData(type.get());
    }

    @SuppressWarnings("unchecked")
    default <T> Optional<T> getExistingData(AttachmentType<T> type) {
        return Optional.ofNullable((T) data().attachments.get(type));
    }

    default <T> Optional<T> getExistingData(Supplier<AttachmentType<T>> type) {
        return getExistingData(type.get());
    }

    default boolean hasData(AttachmentType<?> type) {
        return data().attachments.containsKey(type);
    }

    default <T> boolean hasData(Supplier<AttachmentType<T>> type) {
        return hasData(type.get());
    }

    @SuppressWarnings("unchecked")
    default <T> T setData(AttachmentType<T> type, T value) {
        return (T) data().attachments.put(type, value);
    }

    default <T> T setData(Supplier<AttachmentType<T>> type, T value) {
        return setData(type.get(), value);
    }

    @SuppressWarnings("unchecked")
    default <T> T removeData(AttachmentType<T> type) {
        return (T) data().attachments.remove(type);
    }
}
