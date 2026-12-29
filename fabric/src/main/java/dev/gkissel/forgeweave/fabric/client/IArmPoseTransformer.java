package dev.gkissel.forgeweave.fabric.client;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.world.entity.HumanoidArm;

/** Moves the arms of a player into a pose of ours. */
@FunctionalInterface
public interface IArmPoseTransformer {
    void applyTransform(HumanoidModel<?> model, HumanoidRenderState state, HumanoidArm arm);
}
