package dev.gkissel.forgeweave.caster;

import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Everything the Caster Hub's screen shows, worked out on the server and sent whole when it changes.
 *
 * @param rows      the Casters, from the top of the wall down
 * @param casts     the different casts they have, with the basin block for the basin
 * @param fillFirst whether the first Caster with room gets everything
 * @param status    how many orders wait, or what is wrong with the Hub
 * @param sides     the side settings
 */
public record CasterHubView(List<Row> rows, List<ItemStack> casts, boolean fillFirst, CasterStatus status, SidesView sides) {
    /**
     * One Caster.
     *
     * @param block    its block state, whose front the row shows
     * @param shown    what it is casting, or else the cast it is for
     * @param progress how far the cycle is, from 0 to {@link CasterView#FULL}
     * @param inReach  whether the player stands near enough to open it
     */
    public record Row(BlockPos pos, BlockState block, ItemStack shown, int progress, CasterStatus status, boolean inReach) {
        static final StreamCodec<RegistryFriendlyByteBuf, Row> STREAM_CODEC = StreamCodec.composite(
                BlockPos.STREAM_CODEC, Row::pos,
                ByteBufCodecs.idMapper(Block.BLOCK_STATE_REGISTRY), Row::block,
                ItemStack.OPTIONAL_STREAM_CODEC, Row::shown,
                ByteBufCodecs.VAR_INT, Row::progress,
                CasterStatus.STREAM_CODEC, Row::status,
                ByteBufCodecs.BOOL, Row::inReach,
                Row::new);
    }

    public static final CasterHubView EMPTY = new CasterHubView(List.of(), List.of(), false, CasterStatus.NONE, SidesView.EMPTY);

    public static final StreamCodec<RegistryFriendlyByteBuf, CasterHubView> STREAM_CODEC = StreamCodec.composite(
            Row.STREAM_CODEC.apply(ByteBufCodecs.list()), CasterHubView::rows,
            ItemStack.STREAM_CODEC.apply(ByteBufCodecs.list()), CasterHubView::casts,
            ByteBufCodecs.BOOL, CasterHubView::fillFirst,
            CasterStatus.STREAM_CODEC, CasterHubView::status,
            SidesView.STREAM_CODEC, CasterHubView::sides,
            CasterHubView::new);

    /** How many of the Casters are at work. */
    public int busy() {
        return (int) rows.stream().filter(row -> row.status().level() == CasterStatus.Level.WORKING).count();
    }
}
