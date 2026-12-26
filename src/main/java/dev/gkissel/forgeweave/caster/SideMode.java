package dev.gkissel.forgeweave.caster;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.StringRepresentable;

import net.neoforged.neoforge.network.codec.NeoForgeStreamCodecs;

/** What one face of a block lets through. */
public enum SideMode implements StringRepresentable {
    OFF("off", false, false),
    INPUT("input", true, false),
    OUTPUT("output", false, true),
    IN_AND_OUT("in_and_out", true, true);

    static final StreamCodec<RegistryFriendlyByteBuf, SideMode> STREAM_CODEC =
            NeoForgeStreamCodecs.enumCodec(SideMode.class);

    private final String name;
    private final boolean accepts;
    private final boolean gives;

    SideMode(String name, boolean accepts, boolean gives) {
        this.name = name;
        this.accepts = accepts;
        this.gives = gives;
    }

    /** Whether something outside may put items in here. */
    public boolean accepts() {
        return accepts;
    }

    /** Whether something outside may take items and leftover fluid out here. */
    public boolean gives() {
        return gives;
    }

    static SideMode of(boolean accepts, boolean gives) {
        return accepts ? gives ? IN_AND_OUT : INPUT : gives ? OUTPUT : OFF;
    }

    /** Everything this or {@code other} lets through. */
    public SideMode with(SideMode other) {
        return of(accepts || other.accepts, gives || other.gives);
    }

    /** The mode {@code steps} clicks further on, or back when it is negative. */
    SideMode after(int steps) {
        return values()[Math.floorMod(ordinal() + steps, values().length)];
    }

    /** The mode saved as {@code name}, or {@code fallback} if there is none by that name. */
    static SideMode parse(String name, SideMode fallback) {
        for (SideMode mode : values()) {
            if (mode.name.equals(name)) {
                return mode;
            }
        }
        return fallback;
    }

    @Override
    public String getSerializedName() {
        return name;
    }
}
