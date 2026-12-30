package dev.gkissel.forgeweave.mixin;

import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.world.entity.LivingEntity;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** How a renderer turns and sizes its mob before it draws the model. */
@Mixin(LivingEntityRenderer.class)
public interface LivingEntityRendererAccessor {
    @Invoker("setupRotations")
    void forgeweave$setupRotations(LivingEntity mob, PoseStack poseStack, float bob, float bodyYaw, float partialTick, float scale);

    @Invoker("scale")
    void forgeweave$scale(LivingEntity mob, PoseStack poseStack, float partialTick);
}
