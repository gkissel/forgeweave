package dev.gkissel.forgeweave.fabric.client;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Supplier;

import javax.annotation.Nullable;

import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.particle.v1.ParticleGroupRegistry;
import net.fabricmc.fabric.api.client.render.fluid.v1.FluidRenderingRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.BlockColorRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.PictureInPictureRendererRegistry;
import net.fabricmc.fabric.api.resource.v1.ResourceLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.color.block.BlockTintSource;
import net.minecraft.client.gui.render.pip.PictureInPictureRenderer;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.client.particle.ParticleGroup;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.renderer.block.FluidModel;
import net.minecraft.client.renderer.state.gui.pip.PictureInPictureRenderState;
import net.minecraft.client.renderer.texture.SpriteLoader;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.ModelBakery;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.PreparableReloadListener;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.material.Fluid;

import dev.gkissel.forgeweave.fabric.event.Event;

/** The questions a client asks once as it starts, each answered straight into Fabric's registry for it. */
public final class ClientRegistrationEvents {
    /** Asks for renderers of small three-dimensional scenes in a screen. */
    public static final class RegisterPictureInPictureRenderersEvent extends Event {
        public <T extends PictureInPictureRenderState> void register(Class<T> state, Supplier<PictureInPictureRenderer<T>> renderer) {
            PictureInPictureRendererRegistry.register(context -> renderer.get());
        }
    }

    /** Asks for groups of particles that draw themselves. */
    public static final class RegisterParticleGroupsEvent extends Event {
        public void register(ParticleRenderType type, Function<ParticleEngine, ParticleGroup<?>> group) {
            ParticleGroupRegistry.register(type, group);
        }
    }

    /** Asks how fluids look. */
    public static final class RegisterFluidModelsEvent extends Event {
        public void register(Supplier<? extends Fluid> fluid, FluidModel.Unbaked model) {
            FluidRenderingRegistry.register(fluid.get(), model);
        }
    }

    /** Asks for colors. */
    public static final class RegisterColorHandlersEvent {
        /** Asks for block colors. */
        public static final class BlockTintSources extends Event {
            public void register(List<BlockTintSource> tints, Block... blocks) {
                BlockColorRegistry.register(tints, blocks);
            }
        }

        private RegisterColorHandlersEvent() {}
    }

    /** Asks who wants to know when resource packs load. */
    public static final class AddClientReloadListenersEvent extends Event {
        public void addListener(Identifier id, PreparableReloadListener listener) {
            ResourceLoader.get(PackType.CLIENT_RESOURCES).registerReloadListener(id, listener);
        }
    }

    /** Asks for keys the player can bind. */
    public static final class RegisterKeyMappingsEvent extends Event {
        public void registerCategory(KeyMapping.Category category) {
            KeyMapping.Category.register(category.id());
        }

        public void register(KeyMapping key) {
            KeyMappingHelper.registerKeyMapping(key);
        }
    }

    /** Asks what items and effects do differently on screen. The client mixins look the answers up. */
    public static final class RegisterClientExtensionsEvent extends Event {
        private static final Map<Item, IClientItemExtensions> ITEMS = new HashMap<>();
        private static final Map<MobEffect, IClientMobEffectExtensions> EFFECTS = new HashMap<>();

        public void registerItem(IClientItemExtensions extensions, Item... items) {
            for (Item item : items) {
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

        @Nullable
        public static IClientItemExtensions of(Item item) {
            return ITEMS.get(item);
        }

        @Nullable
        public static IClientMobEffectExtensions of(MobEffect effect) {
            return EFFECTS.get(effect);
        }
    }

    /** Asks who adds to what is known about a player when drawing them. */
    public static final class RegisterRenderStateModifiersEvent extends Event {
        static final Set<AvatarRenderStateModifier> AVATAR = new HashSet<>();

        public void registerAvatarEntityModifier(AvatarRenderStateModifier modifier) {
            AVATAR.add(modifier);
        }
    }

    /** What happens to the models. */
    public static final class ModelEvent {
        /** Every model is made, and a block's can still be traded for another. */
        public static final class ModifyBakingResult extends Event {
            private final ModelBakery.BakingResult models;
            private final SpriteLoader.Preparations blocks;

            public ModifyBakingResult(ModelBakery.BakingResult models, SpriteLoader.Preparations blocks) {
                this.models = models;
                this.blocks = blocks;
            }

            public ModelBakery.BakingResult getBakingResult() {
                return models;
            }

            /** The atlas that goes with these models, which is not on the graphics card yet. */
            public SpriteLoader.Preparations getBlockAtlasPreparations() {
                return blocks;
            }

            /** Finds a texture in that atlas, or gives the missing one. */
            public Function<Identifier, TextureAtlasSprite> getTextureGetter() {
                return name -> {
                    TextureAtlasSprite sprite = blocks.getSprite(name);
                    return sprite == null ? blocks.missing() : sprite;
                };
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

    private ClientRegistrationEvents() {}
}
