package dev.gkissel.forgeweave.fabric.client;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

import com.mojang.blaze3d.vertex.PoseStack;

import net.fabricmc.fabric.api.recipe.v1.sync.SynchronizedRecipes;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.ClientInput;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.level.BlockOutlineRenderState;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;

import dev.gkissel.forgeweave.fabric.event.Event;
import dev.gkissel.forgeweave.fabric.event.ICancellableEvent;
import java.util.Set;
import java.util.stream.Collectors;

/** What happens on a client while the game runs. */
public final class ClientEvents {
    /** A client tick. */
    public static final class ClientTickEvent {
        /** The tick is over. */
        public static final class Post extends Event {}

        private ClientTickEvent() {}
    }

    /** The keys were read and are about to move the player. */
    public static final class MovementInputUpdateEvent extends Event {
        private final Player player;
        private final ClientInput input;

        public MovementInputUpdateEvent(Player player, ClientInput input) {
            this.player = player;
            this.input = input;
        }

        public Player getEntity() {
            return player;
        }

        public ClientInput getInput() {
            return input;
        }
    }

    /** One part of the heads-up display. */
    public static final class RenderGuiLayerEvent {
        /** It is about to be drawn. Cancelling leaves it out. */
        public static final class Pre extends Event implements ICancellableEvent {
            private final Identifier name;
            private final GuiGraphicsExtractor graphics;
            private boolean canceled;

            public Pre(Identifier name, GuiGraphicsExtractor graphics) {
                this.name = name;
                this.graphics = graphics;
            }

            public Identifier getName() {
                return name;
            }

            public GuiGraphicsExtractor getGuiGraphics() {
                return graphics;
            }

            @Override
            public boolean isCanceled() {
                return canceled;
            }

            @Override
            public void setCanceled(boolean canceled) {
                this.canceled = canceled;
            }
        }

        private RenderGuiLayerEvent() {}
    }

    /** An item tooltip. */
    public static final class RenderTooltipEvent {
        /** Its lines are known and it is about to be laid out. */
        public static final class GatherComponents extends Event {
            private final ItemStack stack;
            private int maxWidth = -1;

            public GatherComponents(ItemStack stack) {
                this.stack = stack;
            }

            public ItemStack getItemStack() {
                return stack;
            }

            /** The width long lines wrap at, or -1 for the screen's. */
            public int getMaxWidth() {
                return maxWidth;
            }

            public void setMaxWidth(int maxWidth) {
                this.maxWidth = maxWidth;
            }
        }

        private RenderTooltipEvent() {}
    }

    /** A screen. */
    public static final class ScreenEvent {
        /** One is about to open. */
        public static final class Opening extends Event {
            private Screen screen;

            public Opening(Screen screen) {
                this.screen = screen;
            }

            public Screen getNewScreen() {
                return screen;
            }

            public void setNewScreen(Screen screen) {
                this.screen = screen;
            }
        }

        private ScreenEvent() {}
    }

    /** What is drawn of the world this frame is known, and nothing is drawn yet. */
    public static final class ExtractLevelRenderStateEvent extends Event {
        private final ClientLevel level;
        private final LevelRenderState state;

        public ExtractLevelRenderStateEvent(ClientLevel level, LevelRenderState state) {
            this.level = level;
            this.state = state;
        }

        public ClientLevel getLevel() {
            return level;
        }

        public LevelRenderState getRenderState() {
            return state;
        }
    }

    /** The world's own entities and blocks are handed in for drawing, and more can go with them. Positions are relative to the camera. */
    public static final class SubmitCustomGeometryEvent extends Event {
        private final LevelRenderState state;
        private final SubmitNodeCollector collector;
        private final PoseStack poses;

        public SubmitCustomGeometryEvent(LevelRenderState state, SubmitNodeCollector collector, PoseStack poses) {
            this.state = state;
            this.collector = collector;
            this.poses = poses;
        }

        public LevelRenderState getLevelRenderState() {
            return state;
        }

        public SubmitNodeCollector getSubmitNodeCollector() {
            return collector;
        }

        public PoseStack getPoseStack() {
            return poses;
        }
    }

    /** What happens to the client's own level. */
    public static final class LevelEvent {
        /** The client shows this level no more. */
        public static final class Unload extends Event {
            private final ClientLevel level;

            public Unload(ClientLevel level) {
                this.level = level;
            }

            public ClientLevel getLevel() {
                return level;
            }
        }

        private LevelEvent() {}
    }

    /** The outline of the block under the crosshair is known. */
    public static final class ExtractBlockOutlineRenderStateEvent extends Event {
        /** Draws something with the outline, and says whether the game leaves out its own. */
        @FunctionalInterface
        public interface CustomRenderer {
            boolean render(BlockOutlineRenderState target, MultiBufferSource.BufferSource buffers, PoseStack poses, boolean translucentPass,
                    LevelRenderState level);
        }

        private final ClientLevel level;
        private final BlockHitResult hit;
        private final CollisionContext context;
        private final List<CustomRenderer> renderers = new ArrayList<>();

        public ExtractBlockOutlineRenderStateEvent(ClientLevel level, BlockHitResult hit, CollisionContext context) {
            this.level = level;
            this.hit = hit;
            this.context = context;
        }

        public ClientLevel getLevel() {
            return level;
        }

        public BlockHitResult getHitResult() {
            return hit;
        }

        public CollisionContext getCollisionContext() {
            return context;
        }

        public void addCustomRenderer(CustomRenderer renderer) {
            renderers.add(renderer);
        }

        public List<CustomRenderer> renderers() {
            return renderers;
        }
    }

    /** The player and a server. */
    public static final class ClientPlayerNetworkEvent {
        /** They left it. */
        public static final class LoggingOut extends Event {}

        private ClientPlayerNetworkEvent() {}
    }

    /** The recipes the server sends arrived. */
    public static final class RecipesReceivedEvent extends Event {
        private final RecipeMap recipes;

        public RecipesReceivedEvent(SynchronizedRecipes recipes) {
            this.recipes = new RecipeMap(recipes);
        }

        public RecipeMap getRecipeMap() {
            return recipes;
        }

        /** The types it has recipes of. */
        public Set<RecipeType<?>> getRecipeTypes() {
            return recipes.recipes().recipes().stream().map(recipe -> recipe.value().getType()).collect(Collectors.toSet());
        }
    }

    /** The recipes that came, by type. */
    public record RecipeMap(SynchronizedRecipes recipes) {
        public <I extends RecipeInput, T extends Recipe<I>> Collection<RecipeHolder<T>> byType(RecipeType<T> type) {
            return recipes.getAllOfType(type);
        }
    }

    private ClientEvents() {}
}
