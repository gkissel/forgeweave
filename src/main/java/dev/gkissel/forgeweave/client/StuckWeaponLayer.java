package dev.gkissel.forgeweave.client;

import java.util.List;

import com.mojang.blaze3d.vertex.PoseStack;

import org.joml.Matrix4f;

import net.minecraft.client.Minecraft;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.config.ForgeweaveClientConfig;
import dev.gkissel.forgeweave.entity.StuckWeapons;
import dev.gkissel.forgeweave.item.ForgeweaveItems;
import dev.gkissel.forgeweave.mixin.LivingEntityRendererAccessor;

/**
 * Draws the thrown weapons in a mob's body ({@link StuckWeapons}, issue #1499), as vanilla draws the arrows in a
 * player. Every renderer of a living entity gets one, other mods' too. A mob that is drawn in some other way,
 * such as the ender dragon, shows none.
 */
@EventBusSubscriber(modid = Forgeweave.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
final class StuckWeaponLayer<T extends LivingEntity, M extends EntityModel<T>> extends RenderLayer<T, M> {

    /** Further away than this a used-up weapon is a few pixels and is left out. */
    private static final double VISIBLE_WITHIN_SQR = 48.0 * 48.0;
    /** And further than this its thickness is not seen, which is most of the work. */
    private static final double SOLID_WITHIN_SQR = 10.0 * 10.0;

    /** What does not change while a weapon is in a body, as long as the body has the same model. */
    private record Drawing(StuckAnchor anchor, BakedModel solid, List<BakedModel> flat) {}

    private final LivingEntityRenderer<T, M> renderer;
    private final ItemRenderer items;

    private StuckWeaponLayer(LivingEntityRenderer<T, M> renderer, ItemRenderer items) {
        super(renderer);
        this.renderer = renderer;
        this.items = items;
    }

    @SubscribeEvent
    static void addTo(EntityRenderersEvent.AddLayers event) {
        ItemRenderer items = event.getContext().getItemRenderer();
        for (EntityType<?> type : event.getEntityTypes()) {
            add(event.getRenderer(type), items);
        }
        for (PlayerSkin.Model skin : event.getSkins()) {
            add(event.<EntityRenderer<AbstractClientPlayer>>getSkin(skin), items);
        }
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static void add(EntityRenderer<?> renderer, ItemRenderer items) {
        if (renderer instanceof LivingEntityRenderer living) {
            living.addLayer(new StuckWeaponLayer(living, items));
        }
    }

    @Override
    public void render(PoseStack poseStack, MultiBufferSource buffer, int light, T mob, float limbSwing, float limbSwingAmount,
            float partialTick, float ageInTicks, float netHeadYaw, float headPitch) {
        var stuck = StuckWeapons.in(mob);
        if (stuck.isEmpty() || mob.isInvisible() || !ForgeweaveClientConfig.STUCK_WEAPONS.get()) {
            return;
        }
        double distanceSqr = Minecraft.getInstance().getEntityRenderDispatcher().distanceToSqr(mob);
        for (StuckWeapons.Stuck weapon : stuck) {
            if (weapon.usedUp() && distanceSqr > VISIBLE_WITHIN_SQR) {
                continue;
            }
            ItemStack stack = weapon.stack();
            Drawing drawing;
            if (weapon.drawing instanceof Drawing known && known.anchor().model() == getParentModel()) {
                drawing = known;
            } else {
                BakedModel solid = items.getModel(stack, mob.level(), null, 0);
                drawing = new Drawing(StuckAnchor.find(getParentModel(), modelToBody(mob, partialTick), weapon.place(),
                        mob.getBbWidth()), solid, FlatItemModel.of(solid, stack));
                weapon.drawing = drawing;
            }
            poseStack.pushPose();
            drawing.anchor().apply(poseStack);
            if (stack.is(ForgeweaveItems.TOOL_KUNAI.get())) {
                KunaiRenderer.pointFirst(poseStack);
            } else if (stack.is(ForgeweaveItems.TOOL_FRANCISCA.get())) {
                FranciscaRenderer.edgeFirst(poseStack, 0.0F);
            } else {
                ShurikenRenderer.halfIn(poseStack);
            }
            for (BakedModel model : distanceSqr < SOLID_WITHIN_SQR ? List.of(drawing.solid()) : drawing.flat()) {
                items.render(stack, ItemDisplayContext.NONE, false, poseStack, buffer, light, OverlayTexture.NO_OVERLAY, model);
            }
            poseStack.popPose();
            StuckWeapons.drawn(mob, weapon);
        }
    }

    /** What {@code LivingEntityRenderer#render} has done to the model by now, for a mob that looks along +z. */
    private Matrix4f modelToBody(T mob, float partialTick) {
        var steps = (LivingEntityRendererAccessor) renderer;
        PoseStack poseStack = new PoseStack();
        float scale = mob.getScale();
        poseStack.scale(scale, scale, scale);
        steps.forgeweave$setupRotations(mob, poseStack, mob.tickCount + partialTick, 0.0F, partialTick, scale);
        poseStack.scale(-1.0F, -1.0F, 1.0F);
        steps.forgeweave$scale(mob, poseStack, partialTick);
        poseStack.translate(0.0F, -1.501F, 0.0F);
        return poseStack.last().pose();
    }
}
