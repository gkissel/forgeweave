package dev.gkissel.forgeweave.fabric.client.model;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.BlockElement;
import net.minecraft.client.renderer.block.model.BlockElementFace;
import net.minecraft.client.renderer.block.model.BlockModel;
import net.minecraft.client.renderer.block.model.ItemModelGenerator;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.Material;
import net.minecraft.client.resources.model.ModelState;

/** Makes quads the way the game does, for models made while it runs. */
public final class UnbakedGeometryHelper {
    private static final ItemModelGenerator ITEMS = new ItemModelGenerator();

    /** The flat item with {@code sprite} on it: a front, a back and an edge around each pixel. */
    public static List<BlockElement> createUnbakedItemElements(int tintIndex, TextureAtlasSprite sprite) {
        return ITEMS.processFrames(tintIndex, "layer" + tintIndex, sprite.contents());
    }

    /** Bakes every face with the sprite {@code sprites} has for it. */
    public static List<BakedQuad> bakeElements(List<BlockElement> elements, Function<Material, TextureAtlasSprite> sprites,
            ModelState state) {
        List<BakedQuad> quads = new ArrayList<>();
        for (BlockElement element : elements) {
            element.faces.forEach((side, face) -> quads.add(bake(element, face, sprites.apply(null), side, state)));
        }
        return quads;
    }

    static BakedQuad bake(BlockElement element, BlockElementFace face, TextureAtlasSprite sprite,
            net.minecraft.core.Direction side, ModelState state) {
        return BlockModel.bakeFace(element, face, sprite, side, state);
    }

    private UnbakedGeometryHelper() {}
}
