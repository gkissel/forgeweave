package dev.gkissel.forgeweave.client.tierspread;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import org.jetbrains.annotations.Nullable;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;

import net.neoforged.neoforge.client.model.BakedModelWrapper;
import net.neoforged.neoforge.client.model.data.ModelData;

import dev.gkissel.forgeweave.block.SmelteryControllerBlock;

/**
 * A block model whose textures come from {@link IdleBricks}: the same quads, each with the strip its position
 * picks. It picks when a chunk is built and by the seed vanilla gives random models, so it adds nothing to a
 * frame, and everything that draws the block at that place gets the same one.
 */
final class IdleModel extends BakedModelWrapper<BakedModel> {
    /** The quads are the model's own and few, so what is made of them is kept. */
    private final Map<BakedQuad, Map<IdleBricks.Strip, BakedQuad>> made = new ConcurrentHashMap<>();
    private final Map<BlockState, Set<TextureAtlasSprite>> stills = new ConcurrentHashMap<>();

    IdleModel(BakedModel still) {
        super(still);
    }

    @Override
    public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource random) {
        return getQuads(state, side, random, ModelData.EMPTY, null);
    }

    @Override
    public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource random, ModelData data,
            @Nullable RenderType type) {
        List<BakedQuad> still = super.getQuads(state, side, random, data, type);
        if (state == null || still.isEmpty()) {
            return still; // an item, or nothing
        }
        boolean heats = state.getBlock() instanceof SmelteryControllerBlock && state.getValue(SmelteryControllerBlock.HEATING);
        long pick = Math.abs((int) random.nextLong());
        List<BakedQuad> quads = new ArrayList<>(still.size());
        for (BakedQuad quad : still) {
            IdleBricks.Strip strip = IdleBricks.pick(quad.getSprite(), pick, quad.getDirection(), heats);
            if (strip == null) {
                quads.add(quad);
            } else {
                strip.used = true;
                quads.add(made.computeIfAbsent(quad, key -> new ConcurrentHashMap<>()).computeIfAbsent(strip, key -> on(quad, key)));
            }
        }
        return quads;
    }

    /** Called for every block a chunk is built with, and the one place that tells where that block is. */
    @Override
    public ModelData getModelData(BlockAndTintGetter level, BlockPos pos, BlockState state, ModelData data) {
        if (!(level instanceof ClientLevel)) { // that is something else than a chunk, such as the tier change
            Set<TextureAtlasSprite> moving = stills.computeIfAbsent(state, this::stills);
            if (!moving.isEmpty()) {
                IdleBricks.built(pos, moving);
            }
        }
        return super.getModelData(level, pos, state, data);
    }

    private Set<TextureAtlasSprite> stills(BlockState state) {
        Set<TextureAtlasSprite> found = new HashSet<>();
        for (int side = 0; side <= Direction.values().length; side++) {
            for (BakedQuad quad : super.getQuads(state, side == Direction.values().length ? null : Direction.values()[side], RandomSource.create(0), ModelData.EMPTY, null)) {
                if (IdleBricks.moves(quad.getSprite())) {
                    found.add(quad.getSprite());
                }
            }
        }
        return Set.copyOf(found);
    }

    private static BakedQuad on(BakedQuad quad, IdleBricks.Strip strip) {
        TextureAtlasSprite from = strip.still;
        TextureAtlasSprite to = strip.moving;
        int[] vertices = quad.getVertices().clone();
        int size = vertices.length / 4;
        for (int i = 0; i < 4; i++) {
            int u = i * size + 4;
            vertices[u] = Float.floatToRawIntBits(to.getU(from.getUOffset(Float.intBitsToFloat(vertices[u]))));
            vertices[u + 1] = Float.floatToRawIntBits(to.getV(from.getVOffset(Float.intBitsToFloat(vertices[u + 1]))));
        }
        return new BakedQuad(vertices, quad.getTintIndex(), quad.getDirection(), to, quad.isShade(), quad.hasAmbientOcclusion());
    }
}
