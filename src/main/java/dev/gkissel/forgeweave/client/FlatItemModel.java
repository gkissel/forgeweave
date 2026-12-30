package dev.gkissel.forgeweave.client;

import java.util.ArrayList;
import java.util.List;

import com.mojang.blaze3d.vertex.PoseStack;

import org.jetbrains.annotations.Nullable;

import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

import net.neoforged.neoforge.client.model.BakedModelWrapper;

/**
 * An item's icon without its thickness: the front and the back of each layer, a handful of quads where the
 * whole model has a few hundred. For items that are many and not near (issue #1499).
 */
final class FlatItemModel extends BakedModelWrapper<BakedModel> {

    private final List<BakedQuad> faces;

    private FlatItemModel(BakedModel pass) {
        super(pass);
        List<BakedQuad> all = new ArrayList<>(pass.getQuads(null, null, RandomSource.create(42L)));
        for (Direction side : Direction.values()) {
            all.addAll(pass.getQuads(null, side, RandomSource.create(42L)));
        }
        this.faces = all.stream().filter(quad -> quad.getDirection().getAxis() == Direction.Axis.Z).toList();
    }

    /** One for each layer of {@code model} that is drawn on its own. */
    static List<BakedModel> of(BakedModel model, ItemStack stack) {
        return model.getRenderPasses(stack, true).stream().<BakedModel>map(FlatItemModel::new).toList();
    }

    @Override
    public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource random) {
        return side == null ? faces : List.of();
    }

    @Override
    public BakedModel applyTransform(ItemDisplayContext context, PoseStack poseStack, boolean leftHand) {
        super.applyTransform(context, poseStack, leftHand);
        return this;
    }

    @Override
    public List<BakedModel> getRenderPasses(ItemStack stack, boolean fabulous) {
        return List.of(this);
    }

    @Override
    public List<RenderType> getRenderTypes(ItemStack stack, boolean fabulous) {
        return originalModel.getRenderTypes(stack, fabulous);
    }
}
