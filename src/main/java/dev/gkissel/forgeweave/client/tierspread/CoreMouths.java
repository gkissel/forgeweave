package dev.gkissel.forgeweave.client.tierspread;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.jetbrains.annotations.Nullable;

import com.mojang.blaze3d.platform.NativeImage;

import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.BlockModelShaper;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.client.resources.model.SimpleBakedModel;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.RenderTypeGroup;
import net.neoforged.neoforge.client.RenderTypeHelper;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.model.data.ModelData;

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

    /** The ints of one vertex in a quad, and where its color, texture and light are in them. */
    private static final int VERTEX = 8;
    private static final int COLOR = 3;
    private static final int UV = 4;
    private static final int LIGHT = 6;

    private CoreMouths() {}

    @SubscribeEvent(priority = EventPriority.HIGH)
    static void onModels(ModelEvent.ModifyBakingResult event) {
        Map<ModelResourceLocation, BakedModel> models = event.getModels();
        Map<ModelResourceLocation, BakedModel> made = new HashMap<>();
        for (Block core : List.of(ForgeweaveBlocks.STANDARD_CORE.get(), ForgeweaveBlocks.NETHER_CORE.get(), ForgeweaveBlocks.END_CORE.get(),
                ForgeweaveBlocks.DEEP_CORE.get(), ForgeweaveBlocks.SEARED_FURNACE_CONTROLLER.get())) {
            for (BlockState state : core.getStateDefinition().getPossibleStates()) {
                if (!state.getValue(SmelteryControllerBlock.ACTIVE)) {
                    continue;
                }
                ModelResourceLocation id = BlockModelShaper.stateToModelLocation(state);
                BakedModel model = withMouth(models.get(id), models.get(BlockModelShaper.stateToModelLocation(state.setValue(SmelteryControllerBlock.ACTIVE, false))),
                        state);
                if (model != null) {
                    made.put(id, model);
                }
            }
        }
        models.putAll(made);
    }

    /** @return null if a resource pack or another mod gave the core another shape or fronts without a fire, which then stay as they are */
    @Nullable
    private static BakedModel withMouth(@Nullable BakedModel lit, @Nullable BakedModel dark, BlockState state) {
        Direction facing = state.getValue(SmelteryControllerBlock.FACING);
        boolean heats = state.getValue(SmelteryControllerBlock.HEATING);
        if (lit == null || dark == null || lit.getClass() != SimpleBakedModel.class || dark.getClass() != SimpleBakedModel.class) {
            return null;
        }
        List<BakedQuad> litFront = lit.getQuads(null, facing, RandomSource.create(0));
        List<BakedQuad> darkFront = dark.getQuads(null, facing, RandomSource.create(0));
        if (litFront.size() != 1 || darkFront.size() != 1) {
            return null;
        }
        BakedQuad front = litFront.getFirst();
        if (Arrays.stream(corners(front)).distinct().count() != 4) {
            return null;
        }
        int[] mouth = mouth(front.getSprite().contents(), darkFront.getFirst().getSprite().contents());
        List<BakedQuad> fire = new ArrayList<>();
        PixelRects.consume(mouth, (x0, y0, x1, y1, value) -> fire.add(part(front, x0, y0, x1, y1, heats ? 1 : EMBERS)));
        if (fire.isEmpty()) {
            return null; // the pack's fronts have no fire to be found, and without it a formed core would look like an unformed one
        }
        BakedModel under = heats ? lit : dark;
        SimpleBakedModel.Builder model = new SimpleBakedModel.Builder(under.useAmbientOcclusion(), under.usesBlockLight(), under.isGui3d(),
                under.getTransforms(), ItemOverrides.EMPTY).particle(under.getParticleIcon());
        for (Direction side : Direction.values()) {
            under.getQuads(null, side, RandomSource.create(0)).forEach(quad -> model.addCulledFace(side, quad));
        }
        under.getQuads(null, null, RandomSource.create(0)).forEach(model::addUnculledFace);
        fire.forEach(quad -> model.addCulledFace(facing, quad));
        // A pack's model may have a render type of its own. The one for entities is what falling and carried blocks use.
        RenderType type = under.getRenderTypes(state, RandomSource.create(0), ModelData.EMPTY).asList().getFirst();
        return model.build(new RenderTypeGroup(type, RenderTypeHelper.getEntityRenderType(type, false), RenderTypeHelper.getEntityRenderType(type, true)));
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
                if (burns(one.getPixelRGBA(x, y), other.getPixelRGBA(x, y))) {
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
    private static int[] corners(BakedQuad quad) {
        int[] corners = new int[4];
        for (int i = 0; i < 4; i++) {
            float u = Float.intBitsToFloat(quad.getVertices()[i * VERTEX + UV]);
            float v = Float.intBitsToFloat(quad.getVertices()[i * VERTEX + UV + 1]);
            corners[i] = (quad.getSprite().getUOffset(u) > 0.5F ? 1 : 0) + (quad.getSprite().getVOffset(v) > 0.5F ? 2 : 0);
        }
        return corners;
    }

    /** A rectangle of a full face, in pixels from its texture's top left corner, a little in front of it. */
    private static BakedQuad part(BakedQuad face, int x0, int y0, int x1, int y1, float bright) {
        TextureAtlasSprite sprite = face.getSprite();
        int[] from = face.getVertices();
        float[][] corners = new float[4][];
        int[] corner = corners(face);
        for (int i = 0; i < 4; i++) {
            int at = i * VERTEX;
            corners[corner[i]] = new float[] {Float.intBitsToFloat(from[at]), Float.intBitsToFloat(from[at + 1]), Float.intBitsToFloat(from[at + 2])};
        }
        int[] to = from.clone();
        int level = Math.round(255 * bright);
        int[] out = {face.getDirection().getStepX(), face.getDirection().getStepY(), face.getDirection().getStepZ()};
        for (int i = 0; i < 4; i++) {
            int at = i * VERTEX;
            float u = (corner[i] % 2 == 0 ? x0 : x1) / (float) PixelRects.SIZE;
            float v = (corner[i] < 2 ? y0 : y1) / (float) PixelRects.SIZE;
            for (int axis = 0; axis < 3; axis++) {
                float place = corners[0][axis] + (corners[1][axis] - corners[0][axis]) * u + (corners[2][axis] - corners[0][axis]) * v;
                to[at + axis] = Float.floatToRawIntBits(place + out[axis] * LIFT);
            }
            to[at + UV] = Float.floatToRawIntBits(sprite.getU(u));
            to[at + UV + 1] = Float.floatToRawIntBits(sprite.getV(v));
            to[at + LIGHT] = LightTexture.FULL_BRIGHT;
            to[at + COLOR] = 0xFF000000 | level << 16 | level << 8 | level;
        }
        return new BakedQuad(to, face.getTintIndex(), face.getDirection(), sprite, false, false);
    }
}
