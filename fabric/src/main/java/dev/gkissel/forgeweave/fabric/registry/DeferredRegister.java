package dev.gkissel.forgeweave.fabric.registry;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;

import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;

import dev.gkissel.forgeweave.fabric.event.IEventBus;

/**
 * A list of entries for one registry. {@link #register(IEventBus)} hands the list to {@link
 * Registrations}, which registers every list at once in an order that lets one entry use another.
 */
public class DeferredRegister<T> {
    final ResourceKey<? extends Registry<T>> registryKey;
    final Map<DeferredHolder<T, ? extends T>, Supplier<? extends T>> entries = new LinkedHashMap<>();
    final Map<ResourceLocation, ResourceLocation> aliases = new LinkedHashMap<>();
    private final String namespace;

    protected DeferredRegister(ResourceKey<? extends Registry<T>> registryKey, String namespace) {
        this.registryKey = registryKey;
        this.namespace = namespace;
    }

    public static <T> DeferredRegister<T> create(ResourceKey<? extends Registry<T>> key, String namespace) {
        return new DeferredRegister<>(key, namespace);
    }

    public static <T> DeferredRegister<T> create(Registry<T> registry, String namespace) {
        return new DeferredRegister<>(registry.key(), namespace);
    }

    public static Items createItems(String namespace) {
        return new Items(namespace);
    }

    public static Blocks createBlocks(String namespace) {
        return new Blocks(namespace);
    }

    public static DataComponents createDataComponents(ResourceKey<Registry<DataComponentType<?>>> key, String namespace) {
        return new DataComponents(key, namespace);
    }

    public <I extends T> DeferredHolder<T, I> register(String name, Supplier<? extends I> factory) {
        return register(name, id -> factory.get());
    }

    public <I extends T> DeferredHolder<T, I> register(String name, Function<ResourceLocation, ? extends I> factory) {
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath(namespace, name);
        DeferredHolder<T, I> holder = createHolder(id);
        if (entries.putIfAbsent(holder, () -> factory.apply(id)) != null) {
            throw new IllegalArgumentException("Registered twice: " + id);
        }
        return holder;
    }

    protected <I extends T> DeferredHolder<T, I> createHolder(ResourceLocation id) {
        return DeferredHolder.create(ResourceKey.create(registryKey, id));
    }

    /** Lets saves that hold {@code from} load as {@code to}. */
    public void addAlias(ResourceLocation from, ResourceLocation to) {
        aliases.put(from, to);
    }

    public Collection<DeferredHolder<T, ? extends T>> getEntries() {
        return Collections.unmodifiableSet(entries.keySet());
    }

    public ResourceKey<? extends Registry<T>> getRegistryKey() {
        return registryKey;
    }

    public String getNamespace() {
        return namespace;
    }

    public void register(IEventBus modBus) {
        Registrations.add(this);
    }

    /** Items. */
    public static class Items extends DeferredRegister<Item> {
        protected Items(String namespace) {
            super(Registries.ITEM, namespace);
        }

        @Override
        @SuppressWarnings("unchecked")
        protected <I extends Item> DeferredItem<I> createHolder(ResourceLocation id) {
            return DeferredItem.createItem(id);
        }

        @Override
        public <I extends Item> DeferredItem<I> register(String name, Function<ResourceLocation, ? extends I> factory) {
            return (DeferredItem<I>) super.<I>register(name, factory);
        }

        @Override
        public <I extends Item> DeferredItem<I> register(String name, Supplier<? extends I> factory) {
            return register(name, id -> factory.get());
        }

        public <I extends Item> DeferredItem<I> registerItem(String name, Function<Item.Properties, ? extends I> factory,
                Item.Properties properties) {
            return register(name, () -> factory.apply(properties));
        }

        public <I extends Item> DeferredItem<I> registerItem(String name, Function<Item.Properties, ? extends I> factory) {
            return registerItem(name, factory, new Item.Properties());
        }

        public DeferredItem<Item> registerSimpleItem(String name, Item.Properties properties) {
            return registerItem(name, Item::new, properties);
        }

        public DeferredItem<Item> registerSimpleItem(String name) {
            return registerItem(name, Item::new);
        }

        public DeferredItem<BlockItem> registerSimpleBlockItem(String name, Supplier<? extends Block> block, Item.Properties properties) {
            return registerItem(name, props -> new BlockItem(block.get(), props), properties);
        }

        public DeferredItem<BlockItem> registerSimpleBlockItem(String name, Supplier<? extends Block> block) {
            return registerSimpleBlockItem(name, block, new Item.Properties());
        }

        public DeferredItem<BlockItem> registerSimpleBlockItem(Holder<Block> block, Item.Properties properties) {
            return registerSimpleBlockItem(block.unwrapKey().orElseThrow().location().getPath(), block::value, properties);
        }

        public DeferredItem<BlockItem> registerSimpleBlockItem(Holder<Block> block) {
            return registerSimpleBlockItem(block, new Item.Properties());
        }
    }

    /** Blocks. */
    public static class Blocks extends DeferredRegister<Block> {
        protected Blocks(String namespace) {
            super(Registries.BLOCK, namespace);
        }

        @Override
        @SuppressWarnings("unchecked")
        protected <B extends Block> DeferredBlock<B> createHolder(ResourceLocation id) {
            return DeferredBlock.createBlock(id);
        }

        @Override
        public <B extends Block> DeferredBlock<B> register(String name, Function<ResourceLocation, ? extends B> factory) {
            return (DeferredBlock<B>) super.<B>register(name, factory);
        }

        @Override
        public <B extends Block> DeferredBlock<B> register(String name, Supplier<? extends B> factory) {
            return register(name, id -> factory.get());
        }

        public <B extends Block> DeferredBlock<B> registerBlock(String name,
                Function<BlockBehaviour.Properties, ? extends B> factory, BlockBehaviour.Properties properties) {
            return register(name, () -> factory.apply(properties));
        }

        public DeferredBlock<Block> registerSimpleBlock(String name, BlockBehaviour.Properties properties) {
            return registerBlock(name, Block::new, properties);
        }
    }

    /** Data component types, built through their builder. */
    public static class DataComponents extends DeferredRegister<DataComponentType<?>> {
        protected DataComponents(ResourceKey<Registry<DataComponentType<?>>> key, String namespace) {
            super(key, namespace);
        }

        public <D> DeferredHolder<DataComponentType<?>, DataComponentType<D>> registerComponentType(String name,
                UnaryOperator<DataComponentType.Builder<D>> builder) {
            return register(name, () -> builder.apply(DataComponentType.builder()).build());
        }
    }

    /** Runs {@code action} for every entry, building each one. */
    void build(Consumer<Built<T>> action) {
        entries.forEach((holder, factory) -> action.accept(new Built<>(holder, factory.get())));
    }

    /** An entry and the value built for it. */
    record Built<T>(DeferredHolder<T, ? extends T> holder, T value) {
        @SuppressWarnings("unchecked")
        void bindDirect() {
            ((DeferredHolder<T, T>) holder).bindDirect(value);
        }
    }
}
