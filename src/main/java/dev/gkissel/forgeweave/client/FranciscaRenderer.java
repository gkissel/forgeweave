package dev.gkissel.forgeweave.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;

import dev.gkissel.forgeweave.config.ForgeweaveClientConfig;
import dev.gkissel.forgeweave.entity.FranciscaEntity;
import dev.gkissel.forgeweave.entity.StuckWeapons;

/** A thrown throwing axe as its own item model (issue #1499), turning over its edge the way it flies. */
public class FranciscaRenderer extends EntityRenderer<FranciscaEntity> {

    /** The scale it has in a hand in third person, so that it keeps its size when it is let go. */
    private static final float SCALE = 0.85F;
    /** Blocks it stands back from what it struck, so that only the edge is in it. */
    private static final float EDGE = 0.2F;

    private final ItemRenderer itemRenderer;

    public FranciscaRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.itemRenderer = context.getItemRenderer();
    }

    /** Not while the renderer of the body it is in draws it ({@link StuckWeaponLayer}), nor in the player's own face,
     * nor in a body that is not seen itself. */
    @Override
    public boolean shouldRender(FranciscaEntity entity, Frustum frustum, double x, double y, double z) {
        LivingEntity body = entity.stuckIn();
        if (entity.isStuck() && (!ForgeweaveClientConfig.STUCK_WEAPONS.get() || StuckWeapons.isDrawnInBody(entity)
                || body != null && body.isInvisible() || body == Minecraft.getInstance().getCameraEntity()
                        && Minecraft.getInstance().options.getCameraType().isFirstPerson())) {
            return false;
        }
        return super.shouldRender(entity, frustum, x, y, z);
    }

    @Override
    public void render(FranciscaEntity entity, float entityYaw, float partialTicks, PoseStack poseStack,
            MultiBufferSource buffer, int packedLight) {
        poseStack.pushPose();
        // As for an arrow: +x is the way it flies.
        poseStack.mulPose(Axis.YP.rotationDegrees(Mth.lerp(partialTicks, entity.yRotO, entity.getYRot()) - 90.0F));
        poseStack.mulPose(Axis.ZP.rotationDegrees(Mth.lerp(partialTicks, entity.xRotO, entity.getXRot())));
        edgeFirst(poseStack, entity.spin(partialTicks));
        itemRenderer.renderStatic(entity.ammo(), ItemDisplayContext.NONE, packedLight, OverlayTexture.NO_OVERLAY,
                poseStack, buffer, entity.level(), entity.getId());
        poseStack.popPose();
        super.render(entity, entityYaw, partialTicks, poseStack, buffer, packedLight);
    }

    /** From +x, the way it flies, to its icon, with the edge just inside of what it struck. */
    static void edgeFirst(PoseStack poseStack, float spin) {
        poseStack.translate(-EDGE, 0.0F, 0.0F);
        poseStack.scale(SCALE, SCALE, SCALE);
        poseStack.mulPose(Axis.ZP.rotationDegrees(-spin));
        // The icon's edge looks up and left. Half a turn and an eighth put it in front, with the haft hanging down.
        poseStack.mulPose(Axis.ZP.rotationDegrees(-45.0F));
        poseStack.mulPose(Axis.YP.rotationDegrees(180.0F));
    }

    @Override
    public ResourceLocation getTextureLocation(FranciscaEntity entity) {
        return TextureAtlas.LOCATION_BLOCKS; // the item model's own atlas; this renderer never binds it directly
    }
}
