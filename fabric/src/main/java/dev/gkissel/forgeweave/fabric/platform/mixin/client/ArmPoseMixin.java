package dev.gkissel.forgeweave.fabric.platform.mixin.client;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

import net.minecraft.client.model.HumanoidModel;

/** The two arm poses of ours. {@code ClientLoading} ties them to what moves the arms, {@link HumanoidModelMixin} runs that. */
@Mixin(HumanoidModel.ArmPose.class)
enum ArmPoseMixin {
    FORGEWEAVE_CROSSBOW_CHARGE(true, true),
    FORGEWEAVE_TWO_HANDED(true, true);

    @Shadow
    ArmPoseMixin(boolean twoHanded, boolean affectsOffhandPose) {}
}
