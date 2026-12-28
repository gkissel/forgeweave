package dev.gkissel.forgeweave.fabric.client.model;

import java.util.List;
import java.util.function.Function;

import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.BlockElement;
import net.minecraft.client.renderer.block.model.BlockElementFace;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.Material;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.ModelState;
import net.minecraft.client.resources.model.SimpleBakedModel;
import net.minecraft.core.Direction;

/** The boxes of an ordinary block model, baked with what the file around them says. */
public record ElementsModel(List<BlockElement> elements) implements IUnbakedGeometry<ElementsModel> {
    @Override
    public BakedModel bake(IGeometryBakingContext context, ModelBaker baker, Function<Material, TextureAtlasSprite> spriteGetter,
            ModelState modelState, ItemOverrides overrides) {
        SimpleBakedModel.Builder builder = ((FileContext) context).builder(overrides);
        builder.particle(spriteGetter.apply(context.getMaterial("particle")));
        for (BlockElement element : elements) {
            element.faces.forEach((side, face) -> add(builder, element, face, side, spriteGetter.apply(context.getMaterial(face.texture())), modelState));
        }
        return builder.build();
    }

    private static void add(SimpleBakedModel.Builder builder, BlockElement element, BlockElementFace face, Direction side,
            TextureAtlasSprite sprite, ModelState modelState) {
        BakedQuad quad = UnbakedGeometryHelper.bake(element, face, sprite, side, modelState);
        if (face.cullForDirection() == null) {
            builder.addUnculledFace(quad);
        } else {
            builder.addCulledFace(Direction.rotate(modelState.getRotation().getMatrix(), face.cullForDirection()), quad);
        }
    }
}
