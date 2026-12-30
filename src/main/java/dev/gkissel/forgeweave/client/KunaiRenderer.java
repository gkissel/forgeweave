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

import dev.gkissel.forgeweave.entity.KunaiEntity;

/** A thrown kunai as its own item model (issue #1499), point first and without a spin. */
public class KunaiRenderer extends EntityRenderer<KunaiEntity> {

    /** A little smaller than in the hand, whose scale is 0.85. */
    private static final float SCALE = 0.7F;
    /** Blocks from the middle of the kunai to its point, less what goes into the wall it sticks in. */
    private static final float POINT = 0.3F;

    private final ItemRenderer itemRenderer;

    public KunaiRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.itemRenderer = context.getItemRenderer();
    }

    @Override
    public void render(KunaiEntity entity, float entityYaw, float partialTicks, PoseStack poseStack,
            MultiBufferSource buffer, int packedLight) {
        poseStack.pushPose();
        // As for an arrow: +x is the way it flies.
        poseStack.mulPose(Axis.YP.rotationDegrees(Mth.lerp(partialTicks, entity.yRotO, entity.getYRot()) - 90.0F));
        poseStack.mulPose(Axis.ZP.rotationDegrees(Mth.lerp(partialTicks, entity.xRotO, entity.getXRot())));
        float shake = entity.shakeTime - partialTicks;
        if (shake > 0.0F) {
            poseStack.mulPose(Axis.ZP.rotationDegrees(-Mth.sin(shake * 3.0F) * shake));
        }
        pointFirst(poseStack);
        itemRenderer.renderStatic(entity.ammo(), ItemDisplayContext.NONE, packedLight, OverlayTexture.NO_OVERLAY,
                poseStack, buffer, entity.level(), entity.getId());
        poseStack.popPose();
        super.render(entity, entityYaw, partialTicks, poseStack, buffer, packedLight);
    }

    /** From +x, the way it flies, to its icon, with the point just inside of what it struck. */
    static void pointFirst(PoseStack poseStack) {
        poseStack.translate(-POINT, 0.0F, 0.0F);
        poseStack.scale(SCALE, SCALE, SCALE);
        poseStack.mulPose(Axis.ZP.rotationDegrees(-45.0F)); // The icon's diagonal, grip to point, onto +x.
    }

    @Override
    public ResourceLocation getTextureLocation(KunaiEntity entity) {
        return TextureAtlas.LOCATION_BLOCKS; // the item model's own atlas; this renderer never binds it directly
    }
}
