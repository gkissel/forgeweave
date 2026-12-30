package dev.gkissel.forgeweave.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;
import org.jetbrains.annotations.Nullable;

import dev.gkissel.forgeweave.combat.ForgeweaveInnates;
import dev.gkissel.forgeweave.combat.HeldThrow;
import dev.gkissel.forgeweave.item.AmmoToolItem;

/**
 * How a weapon that is thrown is held with its animations off (issue #1326). {@code client/throwing} moves it
 * otherwise. This leaves everything to vanilla: the swing for a jab, and the trident's raised arm for winding up,
 * which vanilla picks by the item's use animation. Only a weapon that stays in the hand and throws one of many, such
 * as the kunai (issue #1499), has a move of its own: vanilla's first-person one is made for a trident held by its shaft.
 */
final class ThrownWeaponPose implements IClientItemExtensions {

    static final ThrownWeaponPose INSTANCE = new ThrownWeaponPose();

    /** Third person: {@code null} is vanilla's arm. Not asked while the weapon is being wound up. */
    @Nullable
    @Override
    public HumanoidModel.ArmPose getArmPose(LivingEntity holder, InteractionHand hand, ItemStack stack) {
        return null;
    }

    /**
     * First person: {@code false} is vanilla's hand. While a weapon with many throws is aimed it goes up and
     * leans back, from where the model's own display settings hold it.
     */
    @Override
    public boolean applyForgeHandTransform(PoseStack poseStack, LocalPlayer player, HumanoidArm arm, ItemStack stack,
            float partialTick, float equipProcess, float swingProcess) {
        InteractionHand hand = arm == player.getMainArm() ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND;
        if (!(stack.getItem() instanceof AmmoToolItem) || !player.isUsingItem() || player.getUsedItemHand() != hand
                || !(ForgeweaveInnates.of(stack) instanceof ForgeweaveInnates.Innate innate)
                || !(innate.use() instanceof HeldThrow held)) {
            return false;
        }
        float side = arm == HumanoidArm.RIGHT ? 1.0F : -1.0F;
        float raise = Mth.clamp((player.getTicksUsingItem() + partialTick) / held.ticksToAim(stack, player), 0.0F, 1.0F);
        raise = raise * raise * (3.0F - 2.0F * raise);
        poseStack.translate(side * (0.56F - 0.04F * raise), -0.52F + 0.2F * raise, -0.72F + 0.06F * raise);
        poseStack.mulPose(Axis.ZP.rotationDegrees(-10.0F * side * raise));
        poseStack.mulPose(Axis.XP.rotationDegrees(16.0F * raise));
        return true;
    }

    private ThrownWeaponPose() {}
}
