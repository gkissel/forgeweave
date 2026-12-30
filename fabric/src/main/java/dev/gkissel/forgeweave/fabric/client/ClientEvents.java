package dev.gkissel.forgeweave.fabric.client;

import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.Input;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;

import dev.gkissel.forgeweave.fabric.event.Event;
import dev.gkissel.forgeweave.fabric.event.ICancellableEvent;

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
        private final Input input;

        public MovementInputUpdateEvent(Player player, Input input) {
            this.player = player;
            this.input = input;
        }

        public Player getEntity() {
            return player;
        }

        public Input getInput() {
            return input;
        }
    }

    /** A key of the player's. */
    public static final class InputEvent {
        /** The attack key is about to hit or mine something. Cancelling leaves that out. */
        public static final class InteractionKeyMappingTriggered extends Event implements ICancellableEvent {
            private boolean swingHand = true;
            private boolean canceled;

            /** Only the attack key posts this. */
            public boolean isAttack() {
                return true;
            }

            /** Whether the hand still swings when this is canceled. */
            public void setSwingHand(boolean swing) {
                swingHand = swing;
            }

            public boolean shouldSwingHand() {
                return swingHand;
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

        private InputEvent() {}
    }

    /** One part of the heads-up display. */
    public static final class RenderGuiLayerEvent {
        /** It is about to be drawn. Cancelling leaves it out. */
        public static final class Pre extends Event implements ICancellableEvent {
            private final ResourceLocation name;
            private final GuiGraphics graphics;
            private boolean canceled;

            public Pre(ResourceLocation name, GuiGraphics graphics) {
                this.name = name;
                this.graphics = graphics;
            }

            public ResourceLocation getName() {
                return name;
            }

            public GuiGraphics getGuiGraphics() {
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

    /** What the crosshair points at. */
    public static final class RenderHighlightEvent {
        /** The outline of a block is about to be drawn. */
        public static final class Block extends Event {
            private final Camera camera;
            private final BlockHitResult target;
            private final PoseStack poseStack;
            private final MultiBufferSource buffers;

            public Block(Camera camera, BlockHitResult target, PoseStack poseStack, MultiBufferSource buffers) {
                this.camera = camera;
                this.target = target;
                this.poseStack = poseStack;
                this.buffers = buffers;
            }

            public Camera getCamera() {
                return camera;
            }

            public BlockHitResult getTarget() {
                return target;
            }

            public PoseStack getPoseStack() {
                return poseStack;
            }

            public MultiBufferSource getMultiBufferSource() {
                return buffers;
            }
        }

        private RenderHighlightEvent() {}
    }

    /** A part of the world was drawn. */
    public static final class RenderLevelStageEvent extends Event {
        /** Which part. Only the ones shared code asks for are posted. */
        public enum Stage {
            AFTER_BLOCK_ENTITIES
        }

        private final Stage stage;
        private final Camera camera;
        private final PoseStack poseStack;
        private final DeltaTracker partialTick;
        private final Frustum frustum;

        public RenderLevelStageEvent(Stage stage, Camera camera, PoseStack poseStack, DeltaTracker partialTick, Frustum frustum) {
            this.stage = stage;
            this.camera = camera;
            this.poseStack = poseStack;
            this.partialTick = partialTick;
            this.frustum = frustum;
        }

        public DeltaTracker getPartialTick() {
            return partialTick;
        }

        public Frustum getFrustum() {
            return frustum;
        }

        public Stage getStage() {
            return stage;
        }

        public Camera getCamera() {
            return camera;
        }

        public PoseStack getPoseStack() {
            return poseStack;
        }
    }

    private ClientEvents() {}
}
