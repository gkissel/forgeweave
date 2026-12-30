package dev.gkissel.forgeweave.fabric.client;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;

/** Moves the arms of a player into a pose of ours. */
@FunctionalInterface
public interface IArmPoseTransformer {
    void applyTransform(HumanoidModel<?> model, LivingEntity entity, HumanoidArm arm);
}
