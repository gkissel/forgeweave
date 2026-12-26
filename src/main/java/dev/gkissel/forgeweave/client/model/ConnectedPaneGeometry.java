package dev.gkissel.forgeweave.client.model;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

import com.google.gson.JsonDeserializationContext;
import com.google.gson.JsonObject;

import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.Material;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.ModelState;
import net.minecraft.resources.ResourceLocation;

import net.neoforged.neoforge.client.model.geometry.IGeometryBakingContext;
import net.neoforged.neoforge.client.model.geometry.IGeometryLoader;
import net.neoforged.neoforge.client.model.geometry.IUnbakedGeometry;

import dev.gkissel.forgeweave.Forgeweave;

/**
 * A clear glass pane model (issue #1494): the JSON names a glass's eleven connected-texture frames and
 * {@link ConnectedPaneBakedModel} cuts the pane out of them.
 */
public final class ConnectedPaneGeometry implements IUnbakedGeometry<ConnectedPaneGeometry> {
    public static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath(Forgeweave.MODID, "connected_pane");
    public static final IGeometryLoader<ConnectedPaneGeometry> LOADER = ConnectedPaneGeometry::read;

    /** The frames, each named after the sides that connect: {@code u}p, {@code d}own, {@code l}eft, {@code r}ight. */
    public static final List<String> FRAMES =
            List.of("normal", "u", "r", "ud", "ul", "ur", "lr", "udr", "udl", "ulr", "udlr");

    private static final ConnectedPaneGeometry INSTANCE = new ConnectedPaneGeometry();

    private ConnectedPaneGeometry() {}

    private static ConnectedPaneGeometry read(JsonObject json, JsonDeserializationContext context) {
        return INSTANCE;
    }

    @Override
    public BakedModel bake(IGeometryBakingContext context, ModelBaker baker,
            Function<Material, TextureAtlasSprite> spriteGetter, ModelState modelState, ItemOverrides overrides) {
        Map<String, TextureAtlasSprite> frames = new HashMap<>();
        for (String frame : FRAMES) {
            frames.put(frame, spriteGetter.apply(context.getMaterial(frame)));
        }
        return new ConnectedPaneBakedModel(frames, context);
    }
}
