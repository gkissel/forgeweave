package dev.gkissel.forgeweave.client.tierspread;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.jspecify.annotations.Nullable;

import com.mojang.blaze3d.platform.NativeImage;

import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.util.TriState;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.model.DelegateBlockStateModel;
import net.neoforged.neoforge.client.model.quad.MutableQuad;

import dev.gkissel.forgeweave.block.ForgeweaveBlocks;
import dev.gkissel.forgeweave.block.SmelteryControllerBlock;

/**
 * The fire in the mouth of a formed core and of the seared furnace: embers that glow faintly while it is idle, and a
 * fire at full light while it heats ({@link SmelteryControllerBlock#HEATING}). It lights nothing around it.
 *
 * <p>The mouth is where the lit front of a core is brighter than the dark one, so this needs no art of its own and
 * follows the Legacy set and resource packs. Its pixels are drawn a second time in front of the block, from the lit
 * front: over the dark front and dimmed for embers, over the lit one for a fire. Both are at full light, so they look
 * the same by day and at night. The blockstates and models know nothing of it.
 *
 * <p>This comes before {@link IdleBricks}, which then moves these pixels with the rest of the front.
 */
@EventBusSubscriber(modid = "forgeweave", value = Dist.CLIENT)
public final class CoreMouths {
    /** How far the fire is in front of the block, in blocks. In the same plane the two flicker when seen at an angle. */
    private static final float LIFT = 0.1F / 16;
    /** How bright embers are beside a fire. */
    private static final float EMBERS = 0.4F;
    /** By how much one of a pixel's channels has to be brighter to be fire and not the stone around it. */
    private static final int BRIGHTER = 16;
    /** How bright the brightest channel of a fire's darkest pixel is. */
    private static final int DIMMEST = 64;
    /** How far apart the channels of a dark pixel have to be for it to be fire. */
    private static final int COLORED = 16;

    /** The most light a quad can give off by itself. */
    private static final int FULL_LIGHT = 15;

    private CoreMouths() {}

    @SubscribeEvent(priority = EventPriority.HIGH)
    static void onModels(ModelEvent.ModifyBakingResult event) {
        Map<BlockState, BlockStateModel> models = event.getBakingResult().blockStateModels();
        Map<BlockState, BlockStateModel> made = new HashMap<>();
        for (Block core : List.of(ForgeweaveBlocks.STANDARD_CORE.get(), ForgeweaveBlocks.NETHER_CORE.get(), ForgeweaveBlocks.END_CORE.get(),
                ForgeweaveBlocks.DEEP_CORE.get(), ForgeweaveBlocks.SEARED_FURNACE_CONTROLLER.get())) {
            for (BlockState state : core.getStateDefinition().getPossibleStates()) {
                if (!state.getValue(SmelteryControllerBlock.ACTIVE)) {
                    continue;
                }
                BlockStateModel model = withMouth(models.get(state), models.get(state.setValue(SmelteryControllerBlock.ACTIVE, false)), state);
                if (model != null) {
                    made.put(state, model);
                }
            }
        }
        models.putAll(made);
    }

    /** @return null if a resource pack or another mod gave the core another shape or fronts without a fire, which then stay as they are */
    private static @Nullable BlockStateModel withMouth(@Nullable BlockStateModel lit, @Nullable BlockStateModel dark, BlockState state) {
        Direction facing = state.getValue(SmelteryControllerBlock.FACING);
        boolean heats = state.getValue(SmelteryControllerBlock.HEATING);
        BakedQuad front = front(lit, facing);
        BakedQuad darkFront = front(dark, facing);
        if (front == null || darkFront == null) {
            return null;
        }
        List<BakedQuad> fire = new ArrayList<>();
        PixelRects.consume(mouth(front.materialInfo().sprite().contents(), darkFront.materialInfo().sprite().contents()),
                (x0, y0, x1, y1, value) -> fire.add(part(front, x0, y0, x1, y1, heats ? 1 : EMBERS)));
        // Without a fire to be found a formed core would look like an unformed one.
        return fire.isEmpty() ? null : new Burning(heats ? lit : dark, facing, List.copyOf(fire));
    }

    /** The one quad of a core's front, if it is the whole face. */
    private static @Nullable BakedQuad front(@Nullable BlockStateModel model, Direction facing) {
        List<BlockStateModelPart> parts = new ArrayList<>();
        if (model != null) {
            model.collectParts(RandomSource.create(0), parts);
        }
        if (parts.size() != 1 || parts.getFirst().getQuads(facing).size() != 1) {
            return null;
        }
        BakedQuad front = parts.getFirst().getQuads(facing).getFirst();
        return Arrays.stream(corners(new MutableQuad().setFrom(front), front.materialInfo().sprite())).distinct().count() == 4 ? front : null;
    }

    /** A core's model with a fire in front of it. */
    private static final class Burning extends DelegateBlockStateModel {
        private final Direction facing;
        private final List<BakedQuad> fire;

        private Burning(BlockStateModel under, Direction facing, List<BakedQuad> fire) {
            super(under);
            this.facing = facing;
            this.fire = fire;
        }

        @Override
        public void collectParts(RandomSource random, List<BlockStateModelPart> parts) {
            int from = parts.size();
            super.collectParts(random, parts);
            light(parts, from);
        }

        @Override
        public void collectParts(BlockAndTintGetter level, BlockPos pos, BlockState state, RandomSource random, List<BlockStateModelPart> parts) {
            int from = parts.size();
            super.collectParts(level, pos, state, random, parts);
            light(parts, from);
        }

        private void light(List<BlockStateModelPart> parts, int from) {
            if (parts.size() > from) {
                parts.set(from, new Part(parts.get(from), facing, fire));
            }
        }

        /** The model below may give the same key for a core without a fire. */
        @Override
        public Object createGeometryKey(BlockAndTintGetter level, BlockPos pos, BlockState state, RandomSource random) {
            return this;
        }
    }

    private record Part(BlockStateModelPart under, Direction facing, List<BakedQuad> fire) implements BlockStateModelPart {
        @Override
        public List<BakedQuad> getQuads(@Nullable Direction side) {
            if (side != facing) {
                return under.getQuads(side);
            }
            List<BakedQuad> quads = new ArrayList<>(under.getQuads(side));
            quads.addAll(fire);
            return quads;
        }

        @Override
        public boolean useAmbientOcclusion() {
            return under.useAmbientOcclusion();
        }

        @Override
        public TriState ambientOcclusion() {
            return under.ambientOcclusion();
        }

        @Override
        public Material.Baked particleMaterial() {
            return under.particleMaterial();
        }

        @Override
        public int materialFlags() {
            return under.materialFlags();
        }
    }

    /** The pixels of the fire, as {@link PixelRects} wants them. One of a larger texture counts if any part of it burns. */
    private static int[] mouth(SpriteContents lit, SpriteContents dark) {
        int[] cells = new int[PixelRects.SIZE * PixelRects.SIZE];
        if (lit.width() != dark.width() || lit.height() != dark.height() || lit.width() < PixelRects.SIZE || lit.height() < PixelRects.SIZE) {
            return cells;
        }
        NativeImage one = lit.getOriginalImage();
        NativeImage other = dark.getOriginalImage();
        for (int y = 0; y < lit.height(); y++) {
            for (int x = 0; x < lit.width(); x++) {
                if (burns(one.getPixel(x, y), other.getPixel(x, y))) {
                    cells[y * PixelRects.SIZE / lit.height() * PixelRects.SIZE + x * PixelRects.SIZE / lit.width()] = 1;
                }
            }
        }
        return cells;
    }

    /**
     * Whether a pixel is fire, by its color on the lit front and on the dark one: it is brighter there, not close to
     * black, and no dark gray, which is stone that catches the light. The order of the channels does not matter.
     */
    static boolean burns(int lit, int dark) {
        int more = 0;
        int sum = 0;
        int least = 255;
        int most = 0;
        for (int shift = 0; shift < 24; shift += 8) {
            int channel = lit >>> shift & 255;
            int change = channel - (dark >>> shift & 255);
            more = Math.max(more, change);
            sum += change;
            least = Math.min(least, channel);
            most = Math.max(most, channel);
        }
        return more >= BRIGHTER && sum > 0 && most >= DIMMEST && (most - least >= COLORED || most >= 128);
    }

    /** Which corner of its texture each vertex of a quad has: 1 for the right ones and 2 for the lower ones, added up. */
    private static int[] corners(MutableQuad quad, TextureAtlasSprite sprite) {
        int[] corners = new int[4];
        for (int i = 0; i < 4; i++) {
            corners[i] = (quad.uvComponent(i, 0) > (sprite.getU0() + sprite.getU1()) / 2 ? 1 : 0)
                    + (quad.uvComponent(i, 1) > (sprite.getV0() + sprite.getV1()) / 2 ? 2 : 0);
        }
        return corners;
    }

    /** A rectangle of a full face, in pixels from its texture's top left corner, a little in front of it. */
    private static BakedQuad part(BakedQuad face, int x0, int y0, int x1, int y1, float bright) {
        TextureAtlasSprite sprite = face.materialInfo().sprite();
        // It keeps the layer the face is drawn in, which may be a resource pack's choice.
        MutableQuad quad = new MutableQuad().setFrom(face);
        int[] corner = corners(quad, sprite);
        float[][] corners = new float[4][];
        for (int i = 0; i < 4; i++) {
            corners[corner[i]] = new float[] {quad.positionComponent(i, 0), quad.positionComponent(i, 1), quad.positionComponent(i, 2)};
        }
        int level = Math.round(255 * bright);
        int[] out = {face.direction().getStepX(), face.direction().getStepY(), face.direction().getStepZ()};
        for (int i = 0; i < 4; i++) {
            float u = (corner[i] % 2 == 0 ? x0 : x1) / (float) PixelRects.SIZE;
            float v = (corner[i] < 2 ? y0 : y1) / (float) PixelRects.SIZE;
            for (int axis = 0; axis < 3; axis++) {
                float place = corners[0][axis] + (corners[1][axis] - corners[0][axis]) * u + (corners[2][axis] - corners[0][axis]) * v;
                quad.setPositionComponent(i, axis, place + out[axis] * LIFT);
            }
            quad.setUv(i, sprite.getU(u), sprite.getV(v));
        }
        return quad.setColor(0xFF000000 | level << 16 | level << 8 | level).setLightEmission(FULL_LIGHT)
                .setShadeOverride(Direction.UP).setAmbientOcclusion(false).toBakedQuad();
    }
}
