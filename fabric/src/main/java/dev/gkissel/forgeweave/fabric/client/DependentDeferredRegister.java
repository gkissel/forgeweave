package dev.gkissel.forgeweave.fabric.client;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.util.function.Supplier;

import net.fabricmc.fabric.api.client.particle.v1.ParticleProviderRegistry;
import net.minecraft.client.core.registries.BuiltInClientRegistries;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.MenuAccess;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.EntityRenderers;
import net.minecraft.core.WritableRegistry;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;

import dev.gkissel.forgeweave.fabric.event.IEventBus;

/** Lists of client-side things that belong to a registry entry, such as the screen of a menu. */
public abstract class DependentDeferredRegister {
    private final List<Runnable> entries = new ArrayList<>();

    void add(Runnable registration) {
        entries.add(registration);
    }

    /** The entries they belong to are registered before the client starts, so this can go ahead at once. */
    public void register(IEventBus modBus) {
        entries.forEach(Runnable::run);
        entries.clear();
    }

    public static MenuScreen createMenuScreens(String namespace) {
        return new MenuScreen();
    }

    public static BlockEntityRenderers createBlockEntityRenderers(String namespace) {
        return new BlockEntityRenderers();
    }

    public static EntityRenderers createEntityRenderers(String namespace) {
        return new EntityRenderers();
    }

    public static ParticleProviders createParticleProviders(String namespace) {
        return new ParticleProviders();
    }

    /** The screens of menus. */
    public static final class MenuScreen extends DependentDeferredRegister {
        public <M extends AbstractContainerMenu, U extends Screen & MenuAccess<M>> void registerScreen(
                Supplier<? extends MenuType<? extends M>> menu, MenuScreens.ScreenConstructor<M, U> screen) {
            add(() -> MenuScreens.register((WritableRegistry<MenuScreens.ScreenConstructor<?, ?>>)
                    BuiltInClientRegistries.MENU_SCREEN, menu.get(), screen));
        }
    }

    /** The renderers of block entities. */
    public static final class BlockEntityRenderers extends DependentDeferredRegister {
        public <T extends BlockEntity, S extends BlockEntityRenderState> void registerRenderer(
                Supplier<? extends BlockEntityType<? extends T>> type, BlockEntityRendererProvider<T, S> renderer) {
            add(() -> net.minecraft.client.renderer.blockentity.BlockEntityRenderers.register(
                    (WritableRegistry<BlockEntityRendererProvider<?, ?>>) BuiltInClientRegistries.BLOCK_ENTITY_RENDERER,
                    type.get(), renderer));
        }
    }

    /** The renderers of entities. */
    public static final class EntityRenderers extends DependentDeferredRegister {
        public <T extends Entity> void registerRenderer(Supplier<? extends EntityType<? extends T>> type,
                EntityRendererProvider<T> renderer) {
            add(() -> net.minecraft.client.renderer.entity.EntityRenderers.register(
                    BuiltInClientRegistries.ENTITY_RENDERER, type.get(), renderer));
        }
    }

    /** What draws a particle. */
    public static final class ParticleProviders extends DependentDeferredRegister {
        public <T extends ParticleOptions> void registerSpriteRegistration(Supplier<? extends ParticleType<T>> type,
                Function<SpriteSet, ParticleProvider<T>> provider) {
            add(() -> ParticleProviderRegistry.getInstance().register(type.get(), provider::apply));
        }
    }
}
