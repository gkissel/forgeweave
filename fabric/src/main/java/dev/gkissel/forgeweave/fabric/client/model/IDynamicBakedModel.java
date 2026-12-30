package dev.gkissel.forgeweave.fabric.client.model;

import java.util.List;
import java.util.function.Supplier;

import net.fabricmc.fabric.api.renderer.v1.RendererAccess;
import net.fabricmc.fabric.api.renderer.v1.material.RenderMaterial;
import net.fabricmc.fabric.api.renderer.v1.material.ShadeMode;
import net.fabricmc.fabric.api.renderer.v1.mesh.QuadEmitter;
import net.fabricmc.fabric.api.renderer.v1.model.ModelHelper;
import net.fabricmc.fabric.api.renderer.v1.render.RenderContext;
import net.fabricmc.fabric.api.util.TriState;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;

import dev.gkissel.forgeweave.fabric.world.ModelData;

import javax.annotation.Nullable;

/** A model that looks at the place it is drawn. Fabric's renderer hands it that. */
public interface IDynamicBakedModel extends BakedModel {
    @Override
    List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource random, ModelData data,
            @Nullable RenderType renderType);

    @Override
    default List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource random) {
        return getQuads(state, side, random, ModelData.EMPTY, null);
    }

    /** The layer the block is drawn in. The game asks its own list, which has our blocks from {@code BlockLayers}. */
    default ChunkRenderTypeSet getRenderTypes(BlockState state, RandomSource random, ModelData data) {
        return ChunkRenderTypeSet.of(RenderType.solid());
    }

    @Override
    default boolean isVanillaAdapter() {
        return false;
    }

    @Override
    default void emitBlockQuads(BlockAndTintGetter level, BlockState state, BlockPos pos, Supplier<RandomSource> random,
            RenderContext context) {
        ModelData data = getModelData(level, pos, state, level.getModelData(pos));
        // Lit as the game lights its own blocks. Whether the light of the corners is smoothed is the model's word.
        RenderMaterial material = RendererAccess.INSTANCE.getRenderer().materialFinder().shadeMode(ShadeMode.VANILLA)
                .ambientOcclusion(useAmbientOcclusion() ? TriState.DEFAULT : TriState.FALSE).find();
        QuadEmitter emitter = context.getEmitter();
        for (int face = 0; face <= ModelHelper.NULL_FACE_ID; face++) {
            Direction side = ModelHelper.faceFromIndex(face);
            if (context.isFaceCulled(side)) {
                continue;
            }
            for (BakedQuad quad : getQuads(state, side, random.get(), data, null)) {
                emitter.fromVanilla(quad, material, side).emit();
            }
        }
    }
}
