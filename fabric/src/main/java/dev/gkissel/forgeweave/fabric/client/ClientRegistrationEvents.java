package dev.gkissel.forgeweave.fabric.client;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.Function;

import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.particle.v1.ParticleFactoryRegistry;
import net.fabricmc.fabric.api.client.render.fluid.v1.FluidRenderHandlerRegistry;
import net.fabricmc.fabric.api.client.render.fluid.v1.SimpleFluidRenderHandler;
import net.fabricmc.fabric.api.client.rendering.v1.ColorProviderRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.fabricmc.fabric.api.resource.IdentifiableResourceReloadListener;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.color.block.BlockColor;
import net.minecraft.client.color.item.ItemColor;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.MenuAccess;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.Material;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.PreparableReloadListener;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;

import dev.gkissel.forgeweave.fabric.client.model.IGeometryLoader;
import dev.gkissel.forgeweave.fabric.event.Event;
import dev.gkissel.forgeweave.fabric.fluid.FluidType;
import dev.gkissel.forgeweave.fluid.ForgeweaveFluids;

import javax.annotation.Nullable;

/** The questions a client asks as it starts or loads its resources, answered into Fabric's registry for each. */
public final class ClientRegistrationEvents {
    /** Asks for the screen of each menu. */
    public static final class RegisterMenuScreensEvent extends Event {
        public <M extends AbstractContainerMenu, S extends Screen & MenuAccess<M>> void register(MenuType<? extends M> menu,
                MenuScreens.ScreenConstructor<M, S> screen) {
            MenuScreens.register(menu, screen);
        }
    }

    /** Asks for what draws particles. */
    public static final class RegisterParticleProvidersEvent extends Event {
        public <T extends ParticleOptions> void registerSpriteSet(ParticleType<T> type, ParticleEngine.SpriteParticleRegistration<T> provider) {
            ParticleFactoryRegistry.getInstance().register(type, provider::create);
        }
    }

    /** What draws entities and block entities. */
    public static final class EntityRenderersEvent {
        /** Asks for a renderer for each of our own. */
        public static final class RegisterRenderers extends Event {
            public <T extends Entity> void registerEntityRenderer(EntityType<? extends T> type, EntityRendererProvider<T> renderer) {
                EntityRendererRegistry.register(type, renderer);
            }

            public <T extends BlockEntity> void registerBlockEntityRenderer(BlockEntityType<? extends T> type,
                    BlockEntityRendererProvider<T> renderer) {
                BlockEntityRenderers.register(type, renderer);
            }
        }

        /** The renderers of players were just made, and can still be changed. */
        public static final class AddLayers extends Event {
            private final Map<PlayerSkin.Model, EntityRenderer<? extends Player>> players;
            private final EntityRendererProvider.Context context;

            public AddLayers(Map<PlayerSkin.Model, EntityRenderer<? extends Player>> players, EntityRendererProvider.Context context) {
                this.players = players;
                this.context = context;
            }

            public Set<PlayerSkin.Model> getSkins() {
                return players.keySet();
            }

            @Nullable
            public EntityRenderer<? extends Player> getSkin(PlayerSkin.Model skin) {
                return players.get(skin);
            }

            public EntityRendererProvider.Context getContext() {
                return context;
            }
        }

        private EntityRenderersEvent() {}
    }

    /** The models of blocks and items. */
    public static final class ModelEvent {
        /** Asks for the readers of model files that name a {@code loader}. */
        public static final class RegisterGeometryLoaders extends Event {
            private static final Map<ResourceLocation, IGeometryLoader<?>> LOADERS = new HashMap<>();

            public void register(ResourceLocation id, IGeometryLoader<?> loader) {
                LOADERS.put(id, loader);
            }

            @Nullable
            public static IGeometryLoader<?> find(ResourceLocation id) {
                return LOADERS.get(id);
            }
        }

        /** Every model is made, and can still be traded for another. */
        public static final class ModifyBakingResult extends Event {
            private final Map<ModelResourceLocation, BakedModel> models;
            private final Function<Material, TextureAtlasSprite> textures;

            public ModifyBakingResult(Map<ModelResourceLocation, BakedModel> models, Function<Material, TextureAtlasSprite> textures) {
                this.models = models;
                this.textures = textures;
            }

            /** Finds a texture in the atlas that goes with these models, which is not on the graphics card yet. */
            public Function<Material, TextureAtlasSprite> getTextureGetter() {
                return textures;
            }

            public Map<ModelResourceLocation, BakedModel> getModels() {
                return models;
            }
        }

        private ModelEvent() {}
    }

    /** An atlas was put together again and is on the graphics card. */
    public static final class TextureAtlasStitchedEvent extends Event {
        private final TextureAtlas atlas;

        public TextureAtlasStitchedEvent(TextureAtlas atlas) {
            this.atlas = atlas;
        }

        public TextureAtlas getAtlas() {
            return atlas;
        }
    }

    /** Asks for colors. */
    public static final class RegisterColorHandlersEvent {
        /** Asks for block colors. */
        public static final class Block extends Event {
            public void register(BlockColor color, net.minecraft.world.level.block.Block... blocks) {
                ColorProviderRegistry.BLOCK.register(color, blocks);
            }
        }

        /** Asks for item colors. */
        public static final class Item extends Event {
            public void register(ItemColor color, ItemLike... items) {
                ColorProviderRegistry.ITEM.register(color, items);
            }
        }

        private RegisterColorHandlersEvent() {}
    }

    /** Asks who wants to know when resource packs load. */
    public static final class RegisterClientReloadListenersEvent extends Event {
        private static int count;

        public void registerReloadListener(PreparableReloadListener listener) {
            ResourceManagerHelper.get(PackType.CLIENT_RESOURCES).registerReloadListener(new Named(
                    ResourceLocation.fromNamespaceAndPath("forgeweave", "client_" + count++), listener));
        }

        /** Fabric wants a name for each listener. */
        private record Named(ResourceLocation id, PreparableReloadListener listener) implements IdentifiableResourceReloadListener {
            @Override
            public ResourceLocation getFabricId() {
                return id;
            }

            @Override
            public CompletableFuture<Void> reload(PreparationBarrier barrier, ResourceManager manager, ProfilerFiller prepare,
                    ProfilerFiller apply, Executor background, Executor game) {
                return listener.reload(barrier, manager, prepare, apply, background, game);
            }
        }
    }

    /** Asks for keys the player can bind. */
    public static final class RegisterKeyMappingsEvent extends Event {
        public void register(KeyMapping key) {
            KeyBindingHelper.registerKeyBinding(key);
        }
    }

    /** Asks what items, effects and fluids do differently on screen. The client mixins look the answers up. */
    public static final class RegisterClientExtensionsEvent extends Event {
        private static final Map<net.minecraft.world.item.Item, IClientItemExtensions> ITEMS = new HashMap<>();
        private static final Map<MobEffect, IClientMobEffectExtensions> EFFECTS = new HashMap<>();

        public void registerItem(IClientItemExtensions extensions, net.minecraft.world.item.Item... items) {
            for (net.minecraft.world.item.Item item : items) {
                ITEMS.put(item, extensions);
            }
        }

        public void registerMobEffect(IClientMobEffectExtensions extensions, MobEffect... effects) {
            for (MobEffect effect : effects) {
                EFFECTS.put(effect, extensions);
            }
        }

        public boolean isMobEffectRegistered(MobEffect effect) {
            return EFFECTS.containsKey(effect);
        }

        /** Tells Fabric how the fluids of {@code type} look, which is where {@link IClientFluidTypeExtensions#of} reads it. */
        public void registerFluidType(IClientFluidTypeExtensions extensions, FluidType type) {
            for (ForgeweaveFluids.MoltenMetal fluid : ForgeweaveFluids.all()) {
                if (fluid.fluidType().get() == type) {
                    FluidRenderHandlerRegistry.INSTANCE.register(fluid.still().get(), fluid.flowing().get(), new SimpleFluidRenderHandler(
                            extensions.getStillTexture(), extensions.getFlowingTexture(), extensions.getTintColor()));
                }
            }
        }

        @Nullable
        public static IClientItemExtensions of(net.minecraft.world.item.Item item) {
            return ITEMS.get(item);
        }

        @Nullable
        public static IClientMobEffectExtensions of(MobEffect effect) {
            return EFFECTS.get(effect);
        }
    }

    private ClientRegistrationEvents() {}
}
