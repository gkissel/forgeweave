package dev.gkissel.forgeweave.fabric.client.model;

import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.ItemTransforms;
import net.minecraft.client.resources.model.Material;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;

/** What the rest of a model file says. */
public interface IGeometryBakingContext {
    Material getMaterial(String name);

    ItemTransforms getTransforms();

    /** The name in the file's {@code render_type}. */
    @Nullable
    ResourceLocation getRenderTypeHint();

    /** What a name stands for. */
    default Layer getRenderType(ResourceLocation name) {
        return new Layer(switch (name.getPath()) {
            case "cutout" -> RenderType.cutout();
            case "cutout_mipped" -> RenderType.cutoutMipped();
            case "translucent" -> RenderType.translucent();
            case "tripwire" -> RenderType.tripwire();
            default -> RenderType.solid();
        });
    }

    /** How blocks of a render type are drawn. */
    record Layer(RenderType block) {}
}
