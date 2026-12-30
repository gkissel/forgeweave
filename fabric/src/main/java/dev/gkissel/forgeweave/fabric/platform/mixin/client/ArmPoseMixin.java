package dev.gkissel.forgeweave.fabric.platform.mixin.client;

import net.minecraft.client.model.HumanoidModel;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/** The arm poses of ours. {@code ClientLoading} ties them to what moves the arms, {@link HumanoidModelMixin} runs that. */
@Mixin(HumanoidModel.ArmPose.class)
enum ArmPoseMixin {
    FORGEWEAVE_CROSSBOW_CHARGE(true),
    FORGEWEAVE_SPEAR(false),
    FORGEWEAVE_TWO_HANDED(true);

    @Shadow
    ArmPoseMixin(boolean twoHanded) {}
}
