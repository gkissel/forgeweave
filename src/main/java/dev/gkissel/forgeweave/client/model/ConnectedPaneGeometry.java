package dev.gkissel.forgeweave.client.model;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.mojang.serialization.MapCodec;

import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.ResolvableModel;
import net.minecraft.client.resources.model.ResolvedModel;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.resources.Identifier;

import net.neoforged.neoforge.client.model.block.CustomUnbakedBlockStateModel;

import dev.gkissel.forgeweave.Forgeweave;

/**
 * The blockstate side of a clear glass pane (issue #1494): {@code "type": "forgeweave:connected_pane"}
 * and a {@code model} that only names a glass's eleven connected-texture frames. {@link
 * ConnectedPaneBakedModel} cuts the pane out of them.
 */
public final class ConnectedPaneGeometry {
    public static final Identifier ID = Identifier.fromNamespaceAndPath(Forgeweave.MODID, "connected_pane");

    /** The frames, each named after the sides that connect: {@code u}p, {@code d}own, {@code l}eft, {@code r}ight. */
    public static final List<String> FRAMES =
            List.of("normal", "u", "r", "ud", "ul", "ur", "lr", "udr", "udl", "ulr", "udlr");

    private ConnectedPaneGeometry() {}

    public record Unbaked(Identifier model) implements CustomUnbakedBlockStateModel {
        public static final MapCodec<Unbaked> MAP_CODEC =
                Identifier.CODEC.fieldOf("model").xmap(Unbaked::new, Unbaked::model);

        @Override
        public BlockStateModel bake(ModelBaker baker) {
            ResolvedModel textures = baker.getModel(model);
            Map<String, Material.Baked> frames = new HashMap<>();
            for (String frame : FRAMES) {
                frames.put(frame, baker.materials().resolveSlot(textures.getTopTextureSlots(), frame, textures));
            }
            return new ConnectedPaneBakedModel(frames);
        }

        @Override
        public void resolveDependencies(ResolvableModel.Resolver resolver) {
            resolver.markDependency(model);
        }

        @Override
        public MapCodec<Unbaked> codec() {
            return MAP_CODEC;
        }
    }
}
