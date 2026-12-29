package dev.gkissel.forgeweave.fabric.client;

import java.util.List;
import java.util.Locale;

import javax.annotation.Nullable;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.vertex.PoseStack;

import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.BlockModelRenderState;
import net.minecraft.client.renderer.block.BlockModelResolver;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import net.minecraft.client.renderer.state.gui.pip.PictureInPictureRenderState;
import net.minecraft.client.resources.language.LanguageManager;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.util.TriState;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/** What {@code forgeweave.classtweaker} adds to the game's client classes. */
public final class ClientExtensions {
    /** Added to {@code GuiGraphicsExtractor}. */
    public interface Graphics {
        default ScreenRectangle peekScissorStack() {
            return ((GuiGraphicsExtractor) this).scissorStack.peek();
        }

        default void submitGuiElementRenderState(GuiElementRenderState element) {
            ((GuiGraphicsExtractor) this).guiRenderState.addGuiElement(element);
        }

        default void submitPictureInPictureRenderState(PictureInPictureRenderState picture) {
            ((GuiGraphicsExtractor) this).guiRenderState.addPicturesInPictureState(picture);
        }
    }

    /** Added to {@code Minecraft}. */
    public interface Game {
        default BlockModelResolver getBlockModelResolver() {
            return ((Minecraft) this).getEntityRenderDispatcher().blockModelResolver;
        }
    }

    /** Added to {@code KeyMapping}. */
    public interface Keys {
        default InputConstants.Key getKey() {
            return KeyMappingHelper.getBoundKeyOf((KeyMapping) this);
        }
    }

    /** Added to {@code LanguageManager}. */
    public interface Languages {
        default Locale getJavaLocale() {
            return Locale.forLanguageTag(((LanguageManager) this).getSelected().replace('_', '-'));
        }
    }

    /** Added to {@code BlockModelRenderState}. */
    public interface BlockModel {
        /** The game's own state keeps a model's layers together already. */
        default void submitMultiLayer(PoseStack poses, SubmitNodeCollector collector, int light, int overlay, int outline) {
            ((BlockModelRenderState) this).submit(poses, collector, light, overlay, outline);
        }
    }

    /** Added to {@code BlockStateModel}. */
    public interface StateModel {
        /** The model's parts at a place. Only our own models look at the place. */
        default void collectParts(BlockAndTintGetter level, BlockPos pos, BlockState state, RandomSource random,
                List<BlockStateModelPart> output) {
            ((BlockStateModel) this).collectParts(random, output);
        }
    }

    /** Added to {@code BlockStateModelPart}. */
    public interface StateModelPart {
        /** Whether the light of the corners is smoothed, or the game's own answer for the block. */
        default TriState ambientOcclusion() {
            return ((BlockStateModelPart) this).useAmbientOcclusion() ? TriState.DEFAULT : TriState.FALSE;
        }
    }

    /** Added to {@code AbstractContainerScreen}. */
    public interface SlotContents {
        /** Draws what a screen puts over the stack in a slot. The stack itself is there already. */
        default void renderSlotContents(GuiGraphicsExtractor graphics, ItemStack stack, Slot slot, @Nullable String count) {}
    }

    /** Added to {@code BlockEntityRenderer}. */
    public interface BlockEntityBounds<T extends BlockEntity> {
        /** The space a renderer draws in. The game itself draws every block entity of a visible section. */
        default AABB getRenderBoundingBox(T blockEntity) {
            return new AABB(blockEntity.getBlockPos());
        }
    }

    private ClientExtensions() {}
}
