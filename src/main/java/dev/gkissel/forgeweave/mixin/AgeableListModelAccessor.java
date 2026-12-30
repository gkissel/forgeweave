package dev.gkissel.forgeweave.mixin;

import net.minecraft.client.model.AgeableListModel;
import net.minecraft.client.model.geom.ModelPart;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

/** The parts of a cow's, a zombie's or a player's model, and how it moves them for a baby. */
@Mixin(AgeableListModel.class)
public interface AgeableListModelAccessor {
    @Invoker("headParts")
    Iterable<ModelPart> forgeweave$headParts();

    @Invoker("bodyParts")
    Iterable<ModelPart> forgeweave$bodyParts();

    @Accessor("scaleHead")
    boolean forgeweave$scaleHead();

    @Accessor("babyYHeadOffset")
    float forgeweave$babyYHeadOffset();

    @Accessor("babyZHeadOffset")
    float forgeweave$babyZHeadOffset();

    @Accessor("babyHeadScale")
    float forgeweave$babyHeadScale();

    @Accessor("babyBodyScale")
    float forgeweave$babyBodyScale();

    @Accessor("bodyYOffset")
    float forgeweave$bodyYOffset();
}
