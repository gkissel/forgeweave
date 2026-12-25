package dev.gkissel.forgeweave.caster;

import java.util.List;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;

import net.neoforged.neoforge.fluids.FluidStack;

/**
 * Everything the Caster's screen shows beyond its slots, worked out on the server and sent whole when
 * it changes.
 *
 * @param host            the multiblock's name, empty while the Caster is in none
 * @param fromTank        whether it casts from the multiblock's tank
 * @param canUseInput     whether "Own input" can be picked here
 * @param canUseTank      whether "From tank" can be picked here
 * @param fluids          the leftovers, or the multiblock's tank while it casts from that
 * @param capacity        what a full fluid column stands for, in mB
 * @param picked          the index in {@code fluids} being cast from the tank, or -1
 * @param hasFuel         whether there is a fuel gauge at all
 * @param batch           the items being melted, or empty
 * @param progress        how far the cycle is, from 0 to {@link #FULL}
 * @param heating         whether something is melting right now
 * @param active          the cast in use, or {@link CastTarget#DEFAULT} while none is
 * @param selected        the cast for whatever doesn't ask for one of its own
 * @param targets         the target of each input slot
 * @param sides           the side settings
 * @param alloy           an Alloy Caster's alloy and tanks
 */
public record CasterView(Component host, boolean fromTank, boolean canUseInput, boolean canUseTank,
        List<FluidStack> fluids, int capacity, int picked, boolean hasFuel, FluidStack fuel, int energy,
        int energyCapacity, int temperature, ItemStack batch, int progress, boolean heating, CastTarget active,
        CastTarget selected, List<CastTarget> targets, CasterStatus status, SidesView sides, AlloyView alloy) {
    public static final int FULL = 1000;

    public static final CasterView EMPTY = new CasterView(Component.empty(), false, false, false, List.of(), 1, -1,
            false, FluidStack.EMPTY, 0, 0, 0, ItemStack.EMPTY, 0, false, CastTarget.DEFAULT,
            CastTarget.DEFAULT, List.of(), CasterStatus.NONE,
            SidesView.EMPTY, AlloyView.NONE);

    public static final StreamCodec<RegistryFriendlyByteBuf, CasterView> STREAM_CODEC =
            StreamCodec.ofMember(CasterView::write, CasterView::read);

    private static final StreamCodec<RegistryFriendlyByteBuf, List<FluidStack>> FLUIDS =
            FluidStack.STREAM_CODEC.apply(ByteBufCodecs.list());
    private static final StreamCodec<RegistryFriendlyByteBuf, List<CastTarget>> TARGETS =
            CastTarget.STREAM_CODEC.apply(ByteBufCodecs.list());

    /** The target of an input slot. */
    public CastTarget target(int slot) {
        return slot < targets.size() ? targets.get(slot) : CastTarget.DEFAULT;
    }

    private void write(RegistryFriendlyByteBuf buf) {
        ComponentSerialization.STREAM_CODEC.encode(buf, host);
        buf.writeBoolean(fromTank);
        buf.writeBoolean(canUseInput);
        buf.writeBoolean(canUseTank);
        FLUIDS.encode(buf, fluids);
        buf.writeVarInt(capacity);
        buf.writeVarInt(picked);
        buf.writeBoolean(hasFuel);
        FluidStack.OPTIONAL_STREAM_CODEC.encode(buf, fuel);
        buf.writeVarInt(energy);
        buf.writeVarInt(energyCapacity);
        buf.writeVarInt(temperature);
        ItemStack.OPTIONAL_STREAM_CODEC.encode(buf, batch);
        buf.writeVarInt(progress);
        buf.writeBoolean(heating);
        CastTarget.STREAM_CODEC.encode(buf, active);
        CastTarget.STREAM_CODEC.encode(buf, selected);
        TARGETS.encode(buf, targets);
        CasterStatus.STREAM_CODEC.encode(buf, status);
        SidesView.STREAM_CODEC.encode(buf, sides);
        AlloyView.STREAM_CODEC.encode(buf, alloy);
    }

    private static CasterView read(RegistryFriendlyByteBuf buf) {
        return new CasterView(ComponentSerialization.STREAM_CODEC.decode(buf), buf.readBoolean(), buf.readBoolean(),
                buf.readBoolean(), FLUIDS.decode(buf), buf.readVarInt(), buf.readVarInt(), buf.readBoolean(),
                FluidStack.OPTIONAL_STREAM_CODEC.decode(buf), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(),
                ItemStack.OPTIONAL_STREAM_CODEC.decode(buf), buf.readVarInt(), buf.readBoolean(),
                CastTarget.STREAM_CODEC.decode(buf), CastTarget.STREAM_CODEC.decode(buf), TARGETS.decode(buf), CasterStatus.STREAM_CODEC.decode(buf),
                SidesView.STREAM_CODEC.decode(buf), AlloyView.STREAM_CODEC.decode(buf));
    }
}
