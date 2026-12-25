package dev.gkissel.forgeweave.caster;

import java.util.Collections;
import java.util.List;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import dev.gkissel.forgeweave.caster.BlockSides.Face;

/**
 * What the panel for {@link BlockSides} shows, for a menu to send to the player.
 *
 * @param block      the block itself, whose front is drawn in the middle
 * @param modes      by {@link Face}
 * @param inside     a bit for every face that looks into the multiblock
 * @param neighbours by {@link Face}, the name of the block next to it, or nothing for air
 */
public record SidesView(BlockState block, List<SideMode> modes, int inside, boolean pull, boolean push,
        List<Component> neighbours) {
    public static final SidesView EMPTY = new SidesView(Blocks.AIR.defaultBlockState(),
            Collections.nCopies(Face.values().length, SideMode.OFF), 0, false, false,
            Collections.nCopies(Face.values().length, Component.empty()));

    public static final StreamCodec<RegistryFriendlyByteBuf, SidesView> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.idMapper(Block.BLOCK_STATE_REGISTRY), SidesView::block,
            SideMode.STREAM_CODEC.apply(ByteBufCodecs.list(Face.values().length)), SidesView::modes,
            ByteBufCodecs.VAR_INT, SidesView::inside,
            ByteBufCodecs.BOOL, SidesView::pull,
            ByteBufCodecs.BOOL, SidesView::push,
            ComponentSerialization.STREAM_CODEC.apply(ByteBufCodecs.list(Face.values().length)), SidesView::neighbours,
            SidesView::new);

    public SideMode mode(Face face) {
        return modes.get(face.ordinal());
    }

    public boolean isInside(Face face) {
        return (inside & 1 << face.ordinal()) != 0;
    }

    public Component neighbour(Face face) {
        return neighbours.get(face.ordinal());
    }
}
