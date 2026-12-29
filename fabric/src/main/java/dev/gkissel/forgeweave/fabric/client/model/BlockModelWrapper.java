package dev.gkissel.forgeweave.fabric.client.model;

import java.util.List;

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

/** A block's model over another one, which hears where each block of a chunk is. */
public abstract class BlockModelWrapper<T extends BakedModel> extends BakedModelWrapper<T> implements IDynamicBakedModel {
    protected BlockModelWrapper(T originalModel) {
        super(originalModel);
    }

    @Override
    public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource random, ModelData data,
            @Nullable RenderType renderType) {
        return originalModel.getQuads(state, side, random, data, renderType);
    }

    @Override
    public ModelData getModelData(BlockAndTintGetter level, BlockPos pos, BlockState state, ModelData data) {
        return originalModel.getModelData(level, pos, state, data);
    }

    @Override
    public ChunkRenderTypeSet getRenderTypes(BlockState state, RandomSource random, ModelData data) {
        return originalModel.getRenderTypes(state, random, data);
    }

    /** The game's own way to draw a block does not tell a model where that is. */
    @Override
    public boolean isVanillaAdapter() {
        return false;
    }
}
