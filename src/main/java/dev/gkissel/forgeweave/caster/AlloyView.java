package dev.gkissel.forgeweave.caster;

import java.util.List;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;

import dev.gkissel.forgeweave.Forgeweave;

/**
 * What only an Alloy Caster's screen shows. The client has the alloy recipes, so their ids will do.
 *
 * @param picked   the alloy for whatever comes in without asking for one
 * @param active   the alloy being made, which an order may have chosen, or {@link #picked} while idle
 * @param tanks    the mB of each of the active alloy's fluids, in the recipe's order
 * @param capacity what a full tank stands for, in mB
 */
public record AlloyView(Identifier picked, Identifier active, List<Integer> tanks, int capacity) {
    private static final Identifier NO_ALLOY = Identifier.fromNamespaceAndPath(Forgeweave.MODID, "none");

    /** For a Caster that makes no alloys, and for an Alloy Caster in a world without any. */
    public static final AlloyView NONE = new AlloyView(NO_ALLOY, NO_ALLOY, List.of(), 1);

    public static final StreamCodec<RegistryFriendlyByteBuf, AlloyView> STREAM_CODEC = StreamCodec.composite(
            Identifier.STREAM_CODEC, AlloyView::picked,
            Identifier.STREAM_CODEC, AlloyView::active,
            ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list()), AlloyView::tanks,
            ByteBufCodecs.VAR_INT, AlloyView::capacity,
            AlloyView::new);
}
