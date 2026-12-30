package dev.gkissel.forgeweave.client.throwing;

import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidArmorModel;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.EntityModelSet;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.client.throwing.ThrowAnimation.View;
import dev.gkissel.forgeweave.client.throwing.ThrowPose.Bone;

/**
 * First person: the weapon and the arm that holds it, with the player's own skin, sleeve and chestplate. Vanilla
 * draws no arm behind an item.
 *
 * <p>Runs late and not at all once another mod has taken the hand over. Epic Fight does while its battle mode is
 * on, unless a weapon's {@code item_skins} file says not to, and so do the mods that show the whole body.
 */
@EventBusSubscriber(modid = Forgeweave.MODID, value = Dist.CLIENT)
public final class FirstPersonThrow {

    /** Pixels a hand sinks as its weapon is put away, vanilla's. */
    private static final float PUT_AWAY = 9.6F;
    /** Pixels from the shoulder's pivot to the end of the hand, and that pivot in the body. */
    private static final float HAND = 10.0F;
    private static final float SHOULDER_X = 5.0F;
    private static final float SHOULDER_Y = 2.0F;

    /** Seconds since this class drew a hand within which it still counts as the one that does. */
    private static final double STILL_OURS = 0.1;

    private static int frame;
    private static boolean drawingArm;
    private static final ArmArmor[] ARMOR = new ArmArmor[2];

    @SubscribeEvent
    static void nextFrame(RenderFrameEvent.Pre event) {
        frame++;
    }

    /**
     * The end of a throw whose weapon has left the hand. A hand with nothing in it is nobody's in particular, so
     * whoever drew it up to now finishes the move before anyone else takes over.
     */
    @SubscribeEvent(priority = EventPriority.HIGH)
    static void finishThrow(RenderHandEvent event) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player != null && player.getItemInHand(event.getHand()).isEmpty()) {
            ThrowHands.Side side = ThrowHands.view(player, event.getHand());
            if (side.playback.away() && ThrowHands.now(player, event.getPartialTick()) - side.drawn < STILL_OURS) {
                renderHand(event);
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    static void renderHand(RenderHandEvent event) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null || player.isScoping()) {
            return; // Vanilla shows no hands around a spyglass either.
        }
        InteractionHand hand = event.getHand();
        ItemStack stack = player.getItemInHand(hand);
        ItemStack shown = event.getItemStack(); // Runs behind while vanilla lowers what was held before.
        ThrowHands.Side side = ThrowHands.view(player, hand);
        if (side.frame == frame) {
            event.setCanceled(true); // Shaders ask for both hands twice when something see-through is in one of them.
            return;
        }
        double now = ThrowHands.now(player, event.getPartialTick());
        side.asked = now;
        boolean thrown = stack.isEmpty() && side.playback.away(); // Vanilla still lowers what has long been in the air.
        boolean leaving = !thrown && !shown.isEmpty() && shown.getItem() != stack.getItem();
        if (leaving && (ThrowAnimations.of(shown) == null || ThrowAnimations.of(shown) != side.animation)) {
            return;
        }
        if (!leaving && !side.update(player, hand, stack, true, true, now) || !side.playback.active(now)) {
            return;
        }
        event.setCanceled(true);
        side.drawn = now;
        side.frame = frame;
        boolean left = ThrowHands.isLeft(player, hand);
        View view = side.view(true);
        ThrowPose pose = side.playback.pose(view, now);
        PoseStack poseStack = event.getPoseStack();
        MultiBufferSource buffers = event.getMultiBufferSource();
        int light = event.getPackedLight();
        poseStack.pushPose();
        if (hand == InteractionHand.OFF_HAND && stack.isEmpty() && !leaving) {
            // Vanilla shows an empty hand on the other side only, so nothing takes over from this one.
            poseStack.translate(0.0F, -PUT_AWAY / 16.0F * (1.0F - side.playback.weight(now)), 0.0F);
        }
        if (leaving) {
            poseStack.translate(0.0F, -PUT_AWAY / 16.0F * event.getEquipProgress(), 0.0F);
        } else if (event.getSwingProgress() > 0.0F && side.playback.move() != null && !side.playback.move().throwing()
                && side.playback.move() != ThrowMove.JAB) {
            swing(poseStack, event.getSwingProgress(), left);
        }
        if (pose.offArm > 0.0F && hand == InteractionHand.MAIN_HAND && player.getOffhandItem().isEmpty()) {
            poseStack.pushPose();
            poseStack.translate(0.0F, -PUT_AWAY / 16.0F * (1.0F - pose.offArm), 0.0F);
            place(poseStack, pose, Bone.OFF_ARM, left);
            drawArm(player, !left, poseStack, buffers, light, event.getPartialTick());
            poseStack.popPose();
        }
        place(poseStack, pose, Bone.MAIN_ARM, left);
        drawArm(player, left, poseStack, buffers, light, event.getPartialTick());
        ItemStack weapon = leaving ? shown : stack;
        if (pose.weaponVisible() && !weapon.isEmpty()) {
            ThrowHands.drawWeapon(player, weapon, side.animation, view, pose, left, poseStack, buffers, light);
        }
        poseStack.popPose();
    }

    private static void place(PoseStack poseStack, ThrowPose pose, Bone arm, boolean left) {
        Vector3f at = ThrowHands.mirrored(pose.position(arm), left);
        poseStack.translate(at.x / 16.0F, at.y / 16.0F, at.z / 16.0F);
        poseStack.mulPose(ThrowHands.mirrored(pose.rotation(arm), left));
    }

    /** A swing that is no throw, such as at a block. The shape of vanilla's, small enough to keep the arm's end out of view. */
    private static void swing(PoseStack poseStack, float progress, boolean left) {
        float root = Mth.sqrt(progress);
        float side = left ? -1.0F : 1.0F;
        poseStack.translate(side * -0.14F * Mth.sin(root * Mth.PI), 0.08F * Mth.sin(root * Mth.TWO_PI), -0.08F * Mth.sin(progress * Mth.PI));
        poseStack.mulPose(Axis.XP.rotationDegrees(-14.0F * Mth.sin(root * Mth.PI)));
    }

    /** From the end of the hand with y up the arm to the player model's own arm, which hangs down from the shoulder. */
    private static void drawArm(LocalPlayer player, boolean left, PoseStack poseStack, MultiBufferSource buffers, int light,
            float partialTick) {
        if (player.isInvisible()) {
            return;
        }
        boolean slim = player.getSkin().model() == PlayerSkin.Model.SLIM;
        float middle = SHOULDER_X + (slim ? 0.5F : 1.0F);
        poseStack.pushPose();
        poseStack.mulPose(Axis.ZP.rotationDegrees(180.0F));
        poseStack.translate((left ? -middle : middle) / 16.0F, -(SHOULDER_Y + HAND) / 16.0F, 0.0F);
        Minecraft mc = Minecraft.getInstance();
        if (mc.getEntityRenderDispatcher().getRenderer(player) instanceof PlayerRenderer renderer) {
            drawingArm = true;
            try {
                if (left) {
                    renderer.renderLeftHand(poseStack, buffers, light, player);
                } else {
                    renderer.renderRightHand(poseStack, buffers, light, player);
                }
            } finally {
                drawingArm = false;
            }
        }
        armor(mc, slim).render(player, left, poseStack, buffers, light, partialTick);
        poseStack.popPose();
    }

    /**
     * The player's model is about to be drawn as nothing but an arm, by {@link #drawArm}: hangs both straight, where
     * {@link #drawArm} expects them.
     *
     * @return whether it is
     */
    static boolean straighten(HumanoidModel<?> model) {
        if (!drawingArm) {
            return false;
        }
        hang(model.rightArm, -SHOULDER_X);
        hang(model.leftArm, SHOULDER_X);
        return true;
    }

    private static void hang(ModelPart arm, float x) {
        arm.setPos(x, SHOULDER_Y, 0.0F);
        arm.setRotation(0.0F, 0.0F, 0.0F);
    }

    /** The models come from resource packs too. */
    static void forgetModels() {
        ARMOR[0] = null;
        ARMOR[1] = null;
    }

    private static ArmArmor armor(Minecraft mc, boolean slim) {
        ArmArmor armor = ARMOR[slim ? 1 : 0];
        if (armor == null) {
            armor = new ArmArmor(mc, mc.getEntityModels(), slim);
            ARMOR[slim ? 1 : 0] = armor;
        }
        return armor;
    }

    /** The game's own armor layer with everything but one arm of the chestplate hidden, so every mod's armor works. */
    private static final class ArmArmor extends HumanoidArmorLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>,
            HumanoidArmorModel<AbstractClientPlayer>> {

        private boolean left;

        ArmArmor(Minecraft mc, EntityModelSet models, boolean slim) {
            super(parent(new PlayerModel<>(models.bakeLayer(slim ? ModelLayers.PLAYER_SLIM : ModelLayers.PLAYER), slim)),
                    new HumanoidArmorModel<>(models.bakeLayer(slim ? ModelLayers.PLAYER_SLIM_INNER_ARMOR : ModelLayers.PLAYER_INNER_ARMOR)),
                    new HumanoidArmorModel<>(models.bakeLayer(slim ? ModelLayers.PLAYER_SLIM_OUTER_ARMOR : ModelLayers.PLAYER_OUTER_ARMOR)),
                    mc.getModelManager());
        }

        private static RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent(
                PlayerModel<AbstractClientPlayer> model) {
            model.young = false;
            hang(model.rightArm, -SHOULDER_X);
            hang(model.leftArm, SHOULDER_X);
            return new RenderLayerParent<>() {
                @Override
                public PlayerModel<AbstractClientPlayer> getModel() {
                    return model;
                }

                @Nullable
                @Override
                public ResourceLocation getTextureLocation(AbstractClientPlayer player) {
                    return player.getSkin().texture();
                }
            };
        }

        void render(LocalPlayer player, boolean left, PoseStack poseStack, MultiBufferSource buffers, int light, float partialTick) {
            if (player.getItemBySlot(EquipmentSlot.CHEST).isEmpty()) {
                return;
            }
            this.left = left;
            render(poseStack, buffers, light, player, 0.0F, 0.0F, partialTick, player.tickCount + partialTick, 0.0F, 0.0F);
        }

        @Override
        protected void setPartVisibility(HumanoidArmorModel<AbstractClientPlayer> model, EquipmentSlot slot) {
            model.setAllVisible(false);
            if (slot == EquipmentSlot.CHEST) {
                (left ? model.leftArm : model.rightArm).visible = true;
            }
        }
    }

    private FirstPersonThrow() {}
}
