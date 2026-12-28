package dev.gkissel.forgeweave.fabric.registry;

import java.util.Objects;
import java.util.Optional;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.stream.Stream;

import com.mojang.datafixers.util.Either;

import net.minecraft.core.Holder;
import net.minecraft.core.HolderOwner;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagKey;

/**
 * A registry entry that can be named before it is registered. The registry's own holder answers once
 * there is one.
 *
 * <p>The game compares holders by identity in a few places, such as a living entity's map of effects.
 * {@link #unwrap} gives those the registry's holder.
 */
public class DeferredHolder<R, T extends R> extends Holder.Reference<R> implements Supplier<T> {
    private final ResourceKey<R> key;
    private Holder<R> holder;

    protected DeferredHolder(ResourceKey<R> key) {
        // The game only lets its own two holder classes implement Holder, so this extends one of them and
        // answers everything itself.
        super(Type.STAND_ALONE, null, Objects.requireNonNull(key), null);
        this.key = key;
    }

    public static <R, T extends R> DeferredHolder<R, T> create(ResourceKey<R> key) {
        return new DeferredHolder<>(key);
    }

    /** {@code holder}, or the registry's own holder when it is one of these. */
    public static <T> Holder<T> unwrap(Holder<T> holder) {
        return holder instanceof DeferredHolder<T, ?> deferred && deferred.find() != null ? deferred.holder : holder;
    }

    /** For the registries that are not game registries, whose entries have no holder to look up. */
    void bindDirect(T value) {
        holder = Holder.direct(value);
    }

    @SuppressWarnings("unchecked")
    private Holder<R> find() {
        if (holder == null) {
            Registry<R> registry = (Registry<R>) BuiltInRegistries.REGISTRY.getValue(key.registry());
            if (registry != null) {
                holder = registry.get(key).orElse(null);
            }
        }
        return holder;
    }

    private Holder<R> bound() {
        Holder<R> found = find();
        if (found == null) {
            throw new NullPointerException("Not registered yet: " + key);
        }
        return found;
    }

    @Override
    @SuppressWarnings("unchecked")
    public T get() {
        return (T) bound().value();
    }

    @Override
    @SuppressWarnings("unchecked")
    public T value() {
        return (T) bound().value();
    }

    public Optional<T> asOptional() {
        return isBound() ? Optional.of(get()) : Optional.empty();
    }

    public Identifier getId() {
        return key.identifier();
    }

    public ResourceKey<R> getKey() {
        return key;
    }

    @Override
    public ResourceKey<R> key() {
        return key;
    }

    /** The registry's own holder. */
    public Holder<R> getDelegate() {
        return bound();
    }

    @Override
    public boolean isBound() {
        return find() != null && holder.isBound();
    }

    @Override
    public boolean areComponentsBound() {
        return find() != null && holder.areComponentsBound();
    }

    @Override
    public boolean is(Identifier id) {
        return key.identifier().equals(id);
    }

    @Override
    public boolean is(ResourceKey<R> other) {
        return key == other;
    }

    @Override
    public boolean is(Predicate<ResourceKey<R>> test) {
        return test.test(key);
    }

    @Override
    public boolean is(TagKey<R> tag) {
        return find() != null && holder.is(tag);
    }

    @Override
    public boolean is(Holder<R> other) {
        return other.is(key);
    }

    @Override
    public Stream<TagKey<R>> tags() {
        return find() == null ? Stream.empty() : holder.tags();
    }

    @Override
    public DataComponentMap components() {
        return bound().components();
    }

    @Override
    public Either<ResourceKey<R>, R> unwrap() {
        return Either.left(key);
    }

    @Override
    public Optional<ResourceKey<R>> unwrapKey() {
        return Optional.of(key);
    }

    @Override
    public Kind kind() {
        return Kind.REFERENCE;
    }

    @Override
    public boolean canSerializeIn(HolderOwner<R> owner) {
        return find() != null && holder.canSerializeIn(owner);
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof Holder<?> that && that.kind() == Kind.REFERENCE
                && that.unwrapKey().filter(theirs -> theirs == key).isPresent();
    }

    @Override
    public int hashCode() {
        return key.hashCode();
    }

    @Override
    public String toString() {
        return "DeferredHolder{" + key + "}";
    }
}
