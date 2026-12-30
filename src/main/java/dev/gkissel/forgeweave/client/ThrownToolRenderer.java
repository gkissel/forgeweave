package dev.gkissel.forgeweave.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;

import dev.gkissel.forgeweave.client.throwing.ThrowAnimations;
import dev.gkissel.forgeweave.entity.ThrownToolEntity;

/**
 * A thrown tool as its own item model, point first (issue #1326), placed like vanilla's trident.
 * {@link ItemDisplayContext#NONE} is what asks {@link TridentHeldModel} for the shape it has in a hand.
 */
public class ThrownToolRenderer extends EntityRenderer<ThrownToolEntity> {

    private final ItemRenderer itemRenderer;

    public ThrownToolRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.itemRenderer = context.getItemRenderer();
    }

    @Override
    public void render(ThrownToolEntity entity, float entityYaw, float partialTicks, PoseStack poseStack,
            MultiBufferSource buffer, int packedLight) {
        if (entity.isRemoved() && ThrowAnimations.enabled()) {
            return; // Vanilla lets what is picked up fly on for a moment, and by now the hand has it.
        }
        poseStack.pushPose();
        poseStack.mulPose(Axis.YP.rotationDegrees(Mth.rotLerp(partialTicks, entity.yRotO, entity.getYRot()) - 90.0F));
        poseStack.mulPose(Axis.ZP.rotationDegrees(Mth.lerp(partialTicks, entity.xRotO, entity.getXRot()) - 90.0F));
        poseStack.translate(0.5F, 0.5F, 0.5F); // The item renderer centers a block, and this turns around its corner.
        itemRenderer.renderStatic(entity.tool(), ItemDisplayContext.NONE, packedLight, OverlayTexture.NO_OVERLAY,
                poseStack, buffer, entity.level(), entity.getId());
        poseStack.popPose();
        super.render(entity, entityYaw, partialTicks, poseStack, buffer, packedLight);
    }

    @Override
    public ResourceLocation getTextureLocation(ThrownToolEntity entity) {
        return TextureAtlas.LOCATION_BLOCKS; // the item model's own atlas; this renderer never binds it directly
    }
}
