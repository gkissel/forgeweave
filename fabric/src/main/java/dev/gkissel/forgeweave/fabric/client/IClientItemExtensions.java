package dev.gkissel.forgeweave.fabric.client;

import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.Model;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.ItemStack;

import javax.annotation.Nullable;

/** What an item draws in its own way, worn or held. */
public interface IClientItemExtensions {
    /** The model it is worn in. It takes over the pose and the visible parts of {@code original}. */
    default HumanoidModel<?> getHumanoidArmorModel(LivingEntity entity, ItemStack stack, EquipmentSlot slot,
            HumanoidModel<?> original) {
        return original;
    }

    /** The last word on how that model stands. */
    default void setupModelAnimations(LivingEntity entity, ItemStack stack, EquipmentSlot slot, Model model,
            float limbSwing, float limbSwingAmount, float partialTick, float ageInTicks, float netHeadYaw, float headPitch) {}

    /** The color of one worn layer. Zero skips it. */
    default int getArmorLayerTintColor(ItemStack stack, LivingEntity entity, ArmorMaterial.Layer layer, int layerIdx,
            int fallbackColor) {
        return fallbackColor;
    }

    /** How the arms hold it, or {@code null} for the game's own answer. */
    @Nullable
    default HumanoidModel.ArmPose getArmPose(LivingEntity holder, InteractionHand hand, ItemStack stack) {
        return null;
    }

    /** Places it in the first-person hand, or returns {@code false} for the game's own way. */
    default boolean applyForgeHandTransform(PoseStack poseStack, LocalPlayer player, HumanoidArm arm, ItemStack stack,
            float partialTick, float equipProcess, float swingProcess) {
        return false;
    }

    /** What {@code stack} does differently, or {@code null}. */
    @Nullable
    static IClientItemExtensions of(ItemStack stack) {
        return ClientRegistrationEvents.RegisterClientExtensionsEvent.of(stack.getItem());
    }
}
