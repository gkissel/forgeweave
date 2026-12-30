package dev.gkissel.forgeweave.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.state.level.PlayerRenderState;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;
import org.jetbrains.annotations.Nullable;

/**
 * How a weapon that is thrown moves in the hand (issue #1326), the one place its animations go. For now it
 * leaves everything to vanilla: the swing for a jab, and the trident's raised arm for winding up, which
 * vanilla picks by the item's use animation.
 */
final class ThrownWeaponPose implements IClientItemExtensions {

    static final ThrownWeaponPose INSTANCE = new ThrownWeaponPose();

    /** Third person: {@code null} is vanilla's arm. Not asked while the weapon is being wound up. */
    @Nullable
    @Override
    public HumanoidModel.ArmPose getArmPose(LivingEntity holder, InteractionHand hand, ItemStack stack) {
        return null;
    }

    /** First person: {@code false} is vanilla's hand. */
    @Override
    public boolean applyCustomHandTransform(PoseStack poseStack, PlayerRenderState player, HumanoidArm arm, ItemStack stack,
            float partialTick, float equipProcess, float swingProcess) {
        return false;
    }

    private ThrownWeaponPose() {}
}
