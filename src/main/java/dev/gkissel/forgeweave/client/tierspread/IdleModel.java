package dev.gkissel.forgeweave.client.tierspread;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import org.jspecify.annotations.Nullable;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.util.TriState;
import net.minecraft.world.level.block.state.BlockState;

import net.neoforged.neoforge.client.model.DelegateBlockStateModel;
import net.neoforged.neoforge.client.model.quad.MutableQuad;

/**
 * A block model whose textures come from {@link IdleBricks}: the same quads, each with the strip its position
 * picks. It picks when a chunk is built and by the seed vanilla gives random models, so it adds nothing to a
 * frame, and everything that draws the block at that place gets the same one. Without a position, as for a
 * falling block, it stays still.
 */
final class IdleModel extends DelegateBlockStateModel {
    /** The quads are the model's own and few, so what is made of them is kept. */
    private final Map<BakedQuad, Map<IdleBricks.Strip, BakedQuad>> made = new ConcurrentHashMap<>();
    private final Set<TextureAtlasSprite> stills;

    IdleModel(BlockStateModel still, Set<TextureAtlasSprite> stills) {
        super(still);
        this.stills = stills;
    }

    @Override
    public void collectParts(BlockAndTintGetter level, BlockPos pos, BlockState state, RandomSource random, List<BlockStateModelPart> parts) {
        if (!(level instanceof ClientLevel)) { // that is something else than a chunk, such as the tier change
            IdleBricks.built(pos, stills);
        }
        int from = parts.size();
        super.collectParts(level, pos, state, random, parts);
        long pick = Math.abs((int) RandomSource.create(state.getSeed(pos)).nextLong());
        for (int i = from; i < parts.size(); i++) {
            parts.set(i, new Part(this, parts.get(i), pick));
        }
    }

    /** Every position may look different, so nothing may be kept for the state. */
    @Override
    public @Nullable Object createGeometryKey(BlockAndTintGetter level, BlockPos pos, BlockState state, RandomSource random) {
        return null;
    }

    private record Part(IdleModel model, BlockStateModelPart still, long pick) implements BlockStateModelPart {
        @Override
        public List<BakedQuad> getQuads(@Nullable Direction side) {
            List<BakedQuad> quads = new ArrayList<>(still.getQuads(side));
            quads.replaceAll(quad -> {
                IdleBricks.Strip strip = IdleBricks.pick(quad.materialInfo().sprite(), pick, quad.direction());
                if (strip == null) {
                    return quad;
                }
                strip.used = true;
                return model.made.computeIfAbsent(quad, key -> new ConcurrentHashMap<>())
                        .computeIfAbsent(strip, key -> new MutableQuad().setFrom(quad).setSpriteAndMoveUv(new Material.Baked(strip.moving, false)).toBakedQuad());
            });
            return quads;
        }

        @Override
        public boolean useAmbientOcclusion() {
            return still.useAmbientOcclusion();
        }

        @Override
        public TriState ambientOcclusion() {
            return still.ambientOcclusion();
        }

        @Override
        public Material.Baked particleMaterial() {
            return still.particleMaterial();
        }

        @Override
        public int materialFlags() {
            return still.materialFlags() | BakedQuad.FLAG_ANIMATED;
        }
    }
}
