package dev.gkissel.forgeweave.client;

import java.util.ArrayList;
import java.util.List;

import org.joml.Matrix4f;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import net.neoforged.neoforge.fluids.FluidStack;

import org.jspecify.annotations.Nullable;

import dev.gkissel.forgeweave.block.SmelteryControllerBlockEntity;
import dev.gkissel.forgeweave.block.SmelteryStructure;
import dev.gkissel.forgeweave.block.SmelteryTank;
import dev.gkissel.forgeweave.block.TransferBridge;

/**
 * Draws a formed smeltery's molten contents inside its interior (#179 -- the fluid was only ever
 * visible in the controller GUI). Ported from upstream 1.12's {@code SmelteryTankRenderer} plus
 * {@code RenderUtil#renderStackedFluidCuboid} (NOTICE.md): one cuboid per fluid, stacked bottom-up in
 * tank order, each layer's height proportional to its share of the smeltery's capacity, spanning the
 * whole interior footprint and split at block boundaries so the sprite tiles per block instead of
 * being stretched across a 9x9.
 *
 * <p>Same idiom as {@link SearedTankBlockEntityRenderer} (#147), whose {@code quad} helper this
 * reuses: still sprite on every face rather than upstream's separate flowing texture for the sides,
 * drawn on {@link RenderType#translucent()}, tinted by the fluid's client extension.
 *
 * <p>Since the parity gap list's in-world rendering row it also draws the items melting inside, one per
 * interior block, as upstream's {@code SmelteryRenderer} does (see {@link #extractMeltingItems}), and
 * its fluid half is shared with {@link SearedReservoirBlockEntityRenderer} through {@link
 * #extractFluids} and {@link #submitFluids}.
 *
 * <p>Only the bottom layer draws a floor and only the top layer a lid -- the boundary between two
 * stacked layers is two coincident quads that nothing can see between, and skipping them costs
 * nothing but the z-fighting they would otherwise flicker with.
 */
public class SmelteryControllerBlockEntityRenderer implements BlockEntityRenderer<SmelteryControllerBlockEntity, SmelteryControllerBlockEntityRenderer.State> {
    /** Keeps the pool a hair inside the interior walls and floor so it doesn't z-fight them (upstream's {@code FLUID_OFFSET}). */
    static final float INSET = 0.01f;

    /**
     * Shortest a fluid layer may render, in blocks. Upstream's {@code calcLiquidHeights} min of 100
     * out of 1000 per block: a splash of one metal in a big smeltery still gets a visible band rather
     * than a sub-pixel sliver.
     */
    static final float MIN_LAYER_HEIGHT = 0.1f;

    public SmelteryControllerBlockEntityRenderer(BlockEntityRendererProvider.Context context) {}

    /** One fluid band, bottom first, resolved off the block entity for {@link #submitFluids}. */
    record Layer(TextureAtlasSprite sprite, int tint, int light, float height) {}

    /** A stack of fluid bands and its block-local bounds; no layers means nothing to draw. */
    static final class Pool {
        final List<Layer> layers = new ArrayList<>();
        float x1, x2, z1, z2, y;
    }

    /** One melting item: its block-local centre, its interior block's light, and whether it lies flat. */
    record MeltingItem(ItemStackRenderState item, float x, float y, float z, int light, boolean flat) {}

    /** What {@link #submit} needs: the pool and the melting items, both empty for an idle smeltery. */
    public static class State extends BlockEntityRenderState {
        final Pool pool = new Pool();
        final List<MeltingItem> items = new ArrayList<>();
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(SmelteryControllerBlockEntity blockEntity, State state, float partialTick,
            Vec3 cameraPosition, ModelFeatureRenderer.@Nullable CrumblingOverlay breakProgress) {
        BlockEntityRenderer.super.extractRenderState(blockEntity, state, partialTick, cameraPosition, breakProgress);
        state.items.clear();
        state.pool.layers.clear();
        SmelteryStructure structure = blockEntity.structure();
        Level level = blockEntity.getLevel();
        if (structure == null || level == null) {
            return;
        }
        BlockPos min = structure.interiorMin();
        extractFluids(state.pool, blockEntity.tank(), level, blockEntity.getBlockPos(), min, structure.interiorMax(),
                INSET, min);
        extractMeltingItems(blockEntity, level, structure, state.items);
    }

    @Override
    public void submit(State state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
        submitFluids(state.pool, poseStack, collector);
        for (MeltingItem melting : state.items) {
            poseStack.pushPose();
            poseStack.translate(melting.x(), melting.y(), melting.z());
            if (melting.flat()) {
                poseStack.rotateDegrees(Axis.XP, -90f);
            }
            melting.item().submit(poseStack, collector, melting.light(), OverlayTexture.NO_OVERLAY, 0);
            poseStack.popPose();
        }
    }

    /**
     * Upstream {@code SmelteryRenderer#render}'s item loop: each melting item drawn in the interior
     * block its slot maps to (see {@link #slotX}), centred in that block at full size, lit by that
     * block's own light. Anything that is not a block lies flat, rotated -90 degrees about X, as
     * upstream does for every non-{@code ItemBlock}; blocks stand as themselves. Upstream renders
     * with {@code TransformType.NONE}, which is {@link ItemDisplayContext#NONE} here.
     *
     * <p>Reads through {@link SmelteryControllerBlockEntity#itemHandler()}, which is one cached wrapper.
     */
    private static void extractMeltingItems(SmelteryControllerBlockEntity blockEntity, Level level,
            SmelteryStructure structure, List<MeltingItem> out) {
        TransferBridge.ItemStore items = blockEntity.itemHandler();
        int width = structure.width();
        int depth = structure.depth();
        int height = structure.height();
        BlockPos origin = blockEntity.getBlockPos();
        BlockPos min = structure.interiorMin();
        int dx = min.getX() - origin.getX();
        int dy = min.getY() - origin.getY();
        int dz = min.getZ() - origin.getZ();
        ItemModelResolver resolver = Minecraft.getInstance().getItemModelResolver();
        BlockPos.MutableBlockPos lightPos = new BlockPos.MutableBlockPos();
        for (int slot = 0; slot < items.size(); slot++) {
            ItemStack stack = items.getStackInSlot(slot);
            int x = slotX(slot, width, depth);
            int y = slotY(slot, width, depth);
            int z = slotZ(slot, width, depth);
            // Slots past the interior (an inventory not yet resized after the structure shrank) have
            // nowhere to draw.
            if (stack.isEmpty() || y >= height) {
                continue;
            }
            int light = LightCoordsUtil.getLightCoords(level,
                    lightPos.set(min.getX() + x, min.getY() + y, min.getZ() + z));
            ItemStackRenderState item = new ItemStackRenderState();
            resolver.updateForTopItem(item, stack, ItemDisplayContext.NONE, level, null, (int) origin.asLong() + slot);
            out.add(new MeltingItem(item, dx + x + 0.5f, dy + y + 0.5f, dz + z + 0.5f, light,
                    !(stack.getItem() instanceof BlockItem)));
        }
    }

    /**
     * Which interior column a melting slot sits in along X, counted from {@code interiorMin} --
     * upstream's {@code i % layer % xd}. Slots fill a whole floor layer, X fastest then Z, before
     * moving up one block.
     */
    static int slotX(int slot, int width, int depth) {
        return slot % (width * depth) % width;
    }

    /** The interior layer a melting slot sits in, counted from the floor -- upstream's {@code i / layer}. */
    static int slotY(int slot, int width, int depth) {
        return slot / (width * depth);
    }

    /** Which interior row a melting slot sits in along Z -- upstream's {@code i % layer / xd}. */
    static int slotZ(int slot, int width, int depth) {
        return slot % (width * depth) / width;
    }

    /**
     * Reads {@code tank}'s fluids into {@code pool}, stacked bottom-up between {@code min} and {@code
     * max} (inclusive block positions; only their X/Z and the Y span matter), relative to {@code
     * origin}, the block entity's own position. With {@link #submitFluids} this is upstream's {@code
     * SmelteryTankRenderer#renderFluids}, which both the smeltery and the Tinker Tank renderer call:
     * {@code edgeInset} is its {@code offsetToBlockEdge}, how far the pool stays inside the X/Z edges,
     * while the floor and lid always keep {@link #INSET}. {@code lightPos} is where the pool takes its
     * light from.
     */
    static void extractFluids(Pool pool, SmelteryTank tank, Level level, BlockPos origin, BlockPos min, BlockPos max,
            float edgeInset, BlockPos lightPos) {
        List<FluidStack> fluids = tank.fluids();
        if (fluids.isEmpty() || tank.getCapacity() <= 0) {
            return;
        }

        pool.x1 = min.getX() - origin.getX() + edgeInset;
        pool.x2 = max.getX() - origin.getX() + 1f - edgeInset;
        pool.z1 = min.getZ() - origin.getZ() + edgeInset;
        pool.z2 = max.getZ() - origin.getZ() + 1f - edgeInset;
        pool.y = min.getY() - origin.getY() + INSET;

        float[] heights = layerHeights(fluids, tank.getCapacity(), max.getY() - min.getY() + 1f - 2f * INSET);

        // The controller sits in the wall, so the light handed to a block entity renderer is the
        // wall's -- upstream lights the pool from the interior instead, which is what actually shines
        // on it. Fluid luminosity (molten metal is light level 10) floors the block-light channel the
        // same way upstream's getCombinedLight(pos, luminosity) does.
        int interiorLight = LightCoordsUtil.getLightCoords(level, lightPos);
        int skyLight = LightCoordsUtil.sky(interiorLight);
        int blockLight = LightCoordsUtil.block(interiorLight);

        for (int i = 0; i < fluids.size(); i++) {
            FluidStack fluid = fluids.get(i);
            int light = LightCoordsUtil.pack(
                    Math.max(blockLight, fluid.getFluid().getFluidType().getLightLevel(fluid)), skyLight);
            pool.layers.add(new Layer(FluidRenderUtil.stillSprite(fluid), FluidRenderUtil.tint(fluid), light,
                    heights[i]));
        }
    }

    /** Draws what {@link #extractFluids} read. */
    static void submitFluids(Pool pool, PoseStack poseStack, SubmitNodeCollector collector) {
        List<Layer> layers = pool.layers;
        if (layers.isEmpty()) {
            return;
        }
        collector.submitCustomGeometry(poseStack, RenderTypes.translucentMovingBlock(), (last, buffer) -> {
            Matrix4f pose = last.pose();
            float y = pool.y;
            for (int i = 0; i < layers.size(); i++) {
                Layer layer = layers.get(i);
                renderLayer(buffer, pose, layer.sprite(), layer.tint(), layer.light(), OverlayTexture.NO_OVERLAY,
                        pool.x1, y, pool.z1, pool.x2, y + layer.height(), pool.z2, i == 0, i == layers.size() - 1);
                y += layer.height();
            }
        });
    }

    /**
     * The interior, not the controller block -- the pool is drawn several blocks away from the block
     * entity that owns it, and the default unit cube would cull it the moment the controller's own
     * block left the frustum.
     */
    @Override
    public AABB getRenderBoundingBox(SmelteryControllerBlockEntity blockEntity) {
        SmelteryStructure structure = blockEntity.structure();
        return structure == null ? new AABB(blockEntity.getBlockPos()) : structure.interiorBounds();
    }

    /**
     * How tall each fluid's band renders, in blocks, bottom fluid first -- upstream's {@code
     * SmelteryTankRenderer#calcLiquidHeights}.
     *
     * <p>A layer gets its share of {@code maxHeight} by volume, floored at {@link
     * #MIN_LAYER_HEIGHT} so a trace amount is still visible. That floor can push the stack past the
     * interior, so any overflow is taken back off the layers that have room above the floor, in
     * proportion to how much room each has -- upstream removes a pixel at a time from the tallest
     * until it fits, which is the same shape one pass at a time. Like upstream, a smeltery that is
     * not full keeps {@link #MIN_LAYER_HEIGHT} of headroom clear so a nearly-full smeltery still
     * reads as "not full".
     *
     * <p>Pulled out of {@link #submit} as a pure function for the same reason {@code
     * SearedTankBlockEntityRenderer#topY} is: it is the whole height model, and a screenshot is a
     * poor place to check arithmetic. See {@code SmelteryControllerBlockEntityRendererTest}.
     */
    static float[] layerHeights(List<FluidStack> fluids, int capacity, float maxHeight) {
        float[] heights = new float[fluids.size()];
        int total = 0;
        float sum = 0f;
        for (int i = 0; i < fluids.size(); i++) {
            int amount = fluids.get(i).getAmount();
            total += amount;
            heights[i] = Math.max(MIN_LAYER_HEIGHT, amount / (float) capacity * maxHeight);
            sum += heights[i];
        }
        float budget = total < capacity ? maxHeight - MIN_LAYER_HEIGHT : maxHeight;
        float excess = sum - budget;
        if (excess <= 0f) {
            return heights;
        }
        // Compared against a hair rather than zero: twenty layers all sitting exactly on the floor
        // sum to "0.1 * 20" twice over in float, which leaves a headroom of ~1e-7 instead of 0 and
        // would then have the whole overflow taken out of that rounding error.
        float headroom = sum - fluids.size() * MIN_LAYER_HEIGHT;
        for (int i = 0; i < heights.length; i++) {
            heights[i] = headroom > 1e-4f
                    ? heights[i] - (heights[i] - MIN_LAYER_HEIGHT) / headroom * excess
                    // Everything is already at the floor and it still doesn't fit (more fluids than
                    // the interior has room for bands): squeeze them all evenly instead.
                    : heights[i] * budget / sum;
        }
        return heights;
    }

    /**
     * One fluid band as a cuboid in block-local coordinates, split at every block boundary it crosses
     * so each cell gets its own copy of the sprite -- upstream's {@code renderStackedFluidCuboid}
     * walking its {@code xs}/{@code ys}/{@code zs} arrays. Only the outer faces of the whole cuboid
     * are emitted; interior cell walls would never be seen.
     */
    private static void renderLayer(VertexConsumer buffer, Matrix4f pose, TextureAtlasSprite sprite, int tint,
            int light, int overlay, float x1, float y1, float z1, float x2, float y2, float z2,
            boolean floor, boolean lid) {
        if (y2 - y1 <= 0f) {
            return;
        }
        float[] xs = splitAtBlocks(x1, x2);
        float[] ys = splitAtBlocks(y1, y2);
        float[] zs = splitAtBlocks(z1, z2);
        for (int xi = 0; xi < xs.length - 1; xi++) {
            for (int yi = 0; yi < ys.length - 1; yi++) {
                for (int zi = 0; zi < zs.length - 1; zi++) {
                    float cx1 = xs[xi], cx2 = xs[xi + 1];
                    float cy1 = ys[yi], cy2 = ys[yi + 1];
                    float cz1 = zs[zi], cz2 = zs[zi + 1];
                    // Sprite coordinates of this cell's own slice of its block.
                    float ux1 = u(sprite, frac(cx1)), ux2 = u(sprite, frac(cx1) + cx2 - cx1);
                    float uz1 = u(sprite, frac(cz1)), uz2 = u(sprite, frac(cz1) + cz2 - cz1);
                    float vy1 = v(sprite, frac(cy1)), vy2 = v(sprite, frac(cy1) + cy2 - cy1);
                    float vz1 = v(sprite, frac(cz1)), vz2 = v(sprite, frac(cz1) + cz2 - cz1);

                    if (xi == 0) {
                        FluidRenderUtil.quad(buffer, pose,
                                cx1, cy1, cz1, uz1, vy1, cx1, cy1, cz2, uz2, vy1,
                                cx1, cy2, cz2, uz2, vy2, cx1, cy2, cz1, uz1, vy2,
                                -1f, 0f, 0f, tint, light, overlay);
                    }
                    if (xi == xs.length - 2) {
                        FluidRenderUtil.quad(buffer, pose,
                                cx2, cy1, cz1, uz1, vy1, cx2, cy2, cz1, uz1, vy2,
                                cx2, cy2, cz2, uz2, vy2, cx2, cy1, cz2, uz2, vy1,
                                1f, 0f, 0f, tint, light, overlay);
                    }
                    if (zi == 0) {
                        FluidRenderUtil.quad(buffer, pose,
                                cx1, cy1, cz1, ux1, vy1, cx1, cy2, cz1, ux1, vy2,
                                cx2, cy2, cz1, ux2, vy2, cx2, cy1, cz1, ux2, vy1,
                                0f, 0f, -1f, tint, light, overlay);
                    }
                    if (zi == zs.length - 2) {
                        FluidRenderUtil.quad(buffer, pose,
                                cx1, cy1, cz2, ux1, vy1, cx2, cy1, cz2, ux2, vy1,
                                cx2, cy2, cz2, ux2, vy2, cx1, cy2, cz2, ux1, vy2,
                                0f, 0f, 1f, tint, light, overlay);
                    }
                    if (floor && yi == 0) {
                        FluidRenderUtil.quad(buffer, pose,
                                cx1, cy1, cz1, ux1, vz1, cx2, cy1, cz1, ux2, vz1,
                                cx2, cy1, cz2, ux2, vz2, cx1, cy1, cz2, ux1, vz2,
                                0f, -1f, 0f, tint, light, overlay);
                    }
                    if (lid && yi == ys.length - 2) {
                        FluidRenderUtil.quad(buffer, pose,
                                cx1, cy2, cz1, ux1, vz1, cx1, cy2, cz2, ux1, vz2,
                                cx2, cy2, cz2, ux2, vz2, cx2, cy2, cz1, ux2, vz1,
                                0f, 1f, 0f, tint, light, overlay);
                    }
                }
            }
        }
    }

    /**
     * {@code from}, every whole-block boundary strictly between, then {@code to} -- so no cell ever
     * spans more than one block and the sprite tiles instead of stretching. Upstream builds the same
     * arrays inline.
     */
    static float[] splitAtBlocks(float from, float to) {
        int first = (int) Math.floor(from) + 1;
        int last = (int) Math.ceil(to) - 1;
        int inner = Math.max(0, last - first + 1);
        float[] splits = new float[inner + 2];
        splits[0] = from;
        for (int i = 0; i < inner; i++) {
            splits[i + 1] = first + i;
        }
        splits[inner + 1] = to;
        return splits;
    }

    /** Where a coordinate sits inside its own block, 0 to 1. */
    private static float frac(float coordinate) {
        return coordinate - (float) Math.floor(coordinate);
    }

    private static float u(TextureAtlasSprite sprite, float fraction) {
        return sprite.getU0() + (sprite.getU1() - sprite.getU0()) * fraction;
    }

    /** Sprite V runs top-down while world Y runs bottom-up, so this flips {@code fraction}. */
    private static float v(TextureAtlasSprite sprite, float fraction) {
        return sprite.getV1() + (sprite.getV0() - sprite.getV1()) * fraction;
    }
}
