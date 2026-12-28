package dev.gkissel.forgeweave.fabric.client.model;

import java.util.List;

import javax.annotation.Nullable;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.fabricmc.fabric.api.renderer.v1.model.ForwardingBakedModel;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.ModelBlockRenderer;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import dev.gkissel.forgeweave.fabric.world.ModelData;

/**
 * Runs a block's quads through the game's own lighting and hands them on whole. {@code tesselateBlock} is not
 * enough for that: a renderer such as Indigo takes it over for some models and writes single vertices.
 */
public final class BlockQuads {
    public static void tesselate(ModelBlockRenderer renderer, BlockAndTintGetter level, BakedModel model, BlockState state, BlockPos pos,
            PoseStack pose, VertexConsumer out, boolean checkSides, RandomSource random, long seed, int overlay, ModelData data, RenderType type) {
        BakedModel here = new Here(model, data, type);
        Vec3 offset = state.getOffset(level, pos);
        pose.translate(offset.x, offset.y, offset.z);
        if (Minecraft.useAmbientOcclusion() && state.getLightEmission() == 0 && model.useAmbientOcclusion()) {
            renderer.tesselateWithAO(level, here, state, pos, pose, out, checkSides, random, seed, overlay);
        } else {
            renderer.tesselateWithoutAO(level, here, state, pos, pose, out, checkSides, random, seed, overlay);
        }
    }

    /** The model as it looks at one place. */
    private static final class Here extends ForwardingBakedModel {
        private final ModelData data;
        private final RenderType type;

        private Here(BakedModel model, ModelData data, RenderType type) {
            wrapped = model;
            this.data = data;
            this.type = type;
        }

        @Override
        public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource random) {
            return wrapped.getQuads(state, side, random, data, type);
        }
    }

    private BlockQuads() {}
}
