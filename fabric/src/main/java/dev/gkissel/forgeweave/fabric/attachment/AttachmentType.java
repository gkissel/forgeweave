package dev.gkissel.forgeweave.fabric.attachment;

import java.util.function.Predicate;
import java.util.function.Supplier;

import javax.annotation.Nullable;

import com.mojang.serialization.MapCodec;

/** A kind of data an entity can carry. */
public final class AttachmentType<T> {
    final Supplier<T> initial;
    @Nullable
    final MapCodec<T> codec;
    final Predicate<? super T> shouldSave;

    private AttachmentType(Supplier<T> initial, @Nullable MapCodec<T> codec, Predicate<? super T> shouldSave) {
        this.initial = initial;
        this.codec = codec;
        this.shouldSave = shouldSave;
    }

    public static <T> Builder<T> builder(Supplier<T> initial) {
        return new Builder<>(initial);
    }

    /** Builds a type. Without {@link #serialize} the data is not saved. */
    public static final class Builder<T> {
        private final Supplier<T> initial;
        @Nullable
        private MapCodec<T> codec;
        private Predicate<? super T> shouldSave = value -> true;

        private Builder(Supplier<T> initial) {
            this.initial = initial;
        }

        public Builder<T> serialize(MapCodec<T> codec) {
            this.codec = codec;
            return this;
        }

        public Builder<T> serialize(MapCodec<T> codec, Predicate<? super T> shouldSave) {
            this.shouldSave = shouldSave;
            return serialize(codec);
        }

        public AttachmentType<T> build() {
            return new AttachmentType<>(initial, codec, shouldSave);
        }
    }
}
