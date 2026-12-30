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

import dev.gkissel.forgeweave.entity.ThrownToolEntity;

/**
 * A thrown tool as its own item model, point first (issue #1326). {@link ItemDisplayContext#NONE} is what
 * asks {@link SpearHeldModel} for the length the tool has in a hand, so it looks the same in the air.
 */
public class ThrownToolRenderer extends EntityRenderer<ThrownToolEntity> {

    /** The scale the held model has in third person, so that the tool keeps its size when it is let go. */
    private static final float SCALE = 0.85F;
    /** Blocks from the middle of the tool to its point, less what goes into the wall it sticks in. */
    private static final float POINT = 0.75F;

    private final ItemRenderer itemRenderer;

    public ThrownToolRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.itemRenderer = context.getItemRenderer();
    }

    @Override
    public void render(ThrownToolEntity entity, float entityYaw, float partialTicks, PoseStack poseStack,
            MultiBufferSource buffer, int packedLight) {
        poseStack.pushPose();
        // As for an arrow: +x is the way it flies.
        poseStack.mulPose(Axis.YP.rotationDegrees(Mth.lerp(partialTicks, entity.yRotO, entity.getYRot()) - 90.0F));
        poseStack.mulPose(Axis.ZP.rotationDegrees(Mth.lerp(partialTicks, entity.xRotO, entity.getXRot())));
        float shake = entity.shakeTime - partialTicks;
        if (shake > 0.0F) {
            poseStack.mulPose(Axis.ZP.rotationDegrees(-Mth.sin(shake * 3.0F) * shake));
        }
        poseStack.translate(-POINT, 0.0F, 0.0F);
        poseStack.scale(SCALE, SCALE, SCALE);
        poseStack.mulPose(Axis.ZP.rotationDegrees(-45.0F)); // The icon's diagonal, butt to point, onto +x.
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
