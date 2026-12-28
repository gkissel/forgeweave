package dev.gkissel.forgeweave.fabric.client;

import java.util.List;
import java.util.Locale;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.vertex.PoseStack;

import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.language.LanguageManager;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

import dev.gkissel.forgeweave.fabric.client.model.ChunkRenderTypeSet;
import dev.gkissel.forgeweave.fabric.world.ModelData;

import javax.annotation.Nullable;

/** What {@code forgeweave.classtweaker} adds to the game's client classes. */
public final class ClientExtensions {
    /** Added to {@code KeyMapping}. */
    public interface Keys {
        default InputConstants.Key getKey() {
            return KeyBindingHelper.getBoundKeyOf((KeyMapping) (Object) this);
        }
    }

    /** Added to {@code LanguageManager}. */
    public interface Languages {
        default Locale getJavaLocale() {
            return Locale.forLanguageTag(((LanguageManager) (Object) this).getSelected().replace('_', '-'));
        }
    }

    /** Added to {@code Minecraft}. */
    public interface Game {
        default net.minecraft.client.color.item.ItemColors getItemColors() {
            return ((net.minecraft.client.Minecraft) (Object) this).itemColors;
        }
    }

    /** Added to {@code BlockRenderDispatcher}. */
    public interface Blocks {
        /** Draws a block on its own. Our models then show the look they have without a place. */
        default void renderSingleBlock(BlockState state, PoseStack poses, net.minecraft.client.renderer.MultiBufferSource buffers, int light,
                int overlay, ModelData data, @Nullable RenderType renderType) {
            ((net.minecraft.client.renderer.block.BlockRenderDispatcher) (Object) this).renderSingleBlock(state, poses, buffers, light, overlay);
        }
    }

    /** Added to {@code AbstractContainerScreen}. */
    public interface Slots {
        /** Draws over the item in a slot. {@code ContainerScreenMixin} calls it once the game has drawn the item. */
        default void renderSlotContents(net.minecraft.client.gui.GuiGraphics graphics, ItemStack stack, net.minecraft.world.inventory.Slot slot,
                @Nullable String count) {}
    }

    /** Added to {@code BakedModel}: what a model can know about the block or the item it is drawn for. */
    public interface Baked {
        private BakedModel model() {
            return (BakedModel) this;
        }

        default List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource random, ModelData data,
                @Nullable RenderType renderType) {
            return model().getQuads(state, side, random);
        }

        default TextureAtlasSprite getParticleIcon(ModelData data) {
            return model().getParticleIcon();
        }

        /** What the model wants to know about the block at {@code pos}, on top of what its block entity says. */
        default ModelData getModelData(BlockAndTintGetter level, BlockPos pos, BlockState state, ModelData data) {
            return data;
        }

        /** The layer the chunk draws a block of {@code state} in. */
        default ChunkRenderTypeSet getRenderTypes(BlockState state, RandomSource random, ModelData data) {
            return ChunkRenderTypeSet.of(ItemBlockRenderTypes.getChunkRenderType(state));
        }

        /** Places the model for {@code context} and returns the one to draw there. {@code ItemRendererMixin} calls it. */
        default BakedModel applyTransform(ItemDisplayContext context, PoseStack poseStack, boolean leftHand) {
            model().getTransforms().getTransform(context).apply(leftHand, poseStack);
            return model();
        }

        /** The models an item is drawn from. The game draws one. */
        default List<BakedModel> getRenderPasses(ItemStack stack, boolean fabulous) {
            return List.of(model());
        }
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
