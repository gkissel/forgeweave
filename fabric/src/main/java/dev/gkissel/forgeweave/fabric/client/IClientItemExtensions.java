package dev.gkissel.forgeweave.fabric.client;

import javax.annotation.Nullable;

import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.state.level.PlayerRenderState;
import net.minecraft.client.resources.model.EquipmentClientInfo;
import net.minecraft.resources.Identifier;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

/** What an item draws in its own way, worn or held. */
public interface IClientItemExtensions {
    default Model getGenericArmorModel(ItemStack stack, EquipmentClientInfo.LayerType layerType, Model original) {
        return original;
    }

    /** The color of one worn layer. Zero skips it. */
    default int getArmorLayerTintColor(ItemStack stack, EquipmentClientInfo.Layer layer, int layerIdx, int fallbackColor) {
        return fallbackColor;
    }

    @Nullable
    default Identifier getArmorTexture(ItemStack stack, EquipmentClientInfo.LayerType type, EquipmentClientInfo.Layer layer,
            Identifier fallback) {
        return fallback;
    }

    /** How the arms hold it, or {@code null} for the game's own answer. */
    @Nullable
    default HumanoidModel.ArmPose getArmPose(LivingEntity holder, InteractionHand hand, ItemStack stack) {
        return null;
    }

    /** Places it in the first-person hand, or returns {@code false} for the game's own way. */
    default boolean applyCustomHandTransform(PoseStack poseStack, PlayerRenderState renderState, HumanoidArm arm,
            ItemStack stack, float partialTick, float equipProcess, float swingProcess) {
        return false;
    }
}
