package dev.gkissel.forgeweave.caster;

import javax.annotation.Nullable;

import com.mojang.serialization.Codec;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

/**
 * What a stack in a Caster's input should be cast with: whatever the player marked as the default, the
 * basin, or one particular cast. It names the cast item and never a rack position, so moving casts
 * around the rack changes nothing about an order that is already waiting.
 *
 * @param alloy the alloy recipe an order for an Alloy Caster asks for, or {@code null} for the picked one.
 *              A seared Caster has no use for it
 */
public record CastTarget(@Nullable Item cast, boolean isBasin, @Nullable ResourceLocation alloy) {
    public static final CastTarget DEFAULT = new CastTarget(null, false);
    public static final CastTarget BASIN = new CastTarget(null, true);

    /** Between the cast and the alloy in {@link #key}. No id contains it. */
    private static final char KEY_ALLOY = '@';
    private static final String KEY_DEFAULT = "default";
    private static final String KEY_BASIN = "basin";

    /** Saved as {@code default}, {@code basin} or an item id. A cast whose mod is gone reads back as the default. */
    public static final Codec<CastTarget> CODEC = Codec.STRING.xmap(CastTarget::parse, CastTarget::key);
    public static final StreamCodec<RegistryFriendlyByteBuf, CastTarget> STREAM_CODEC =
            ByteBufCodecs.STRING_UTF8.map(CastTarget::parse, CastTarget::key).cast();

    public CastTarget(@Nullable Item cast, boolean isBasin) {
        this(cast, isBasin, null);
    }

    public static CastTarget of(Item cast) {
        return cast == Items.AIR ? DEFAULT : new CastTarget(cast, false);
    }

    /** Whether this names its own cast, and so ignores which one is marked as the default. */
    public boolean isFixed() {
        return isBasin || cast != null;
    }

    /** The same cast for {@code alloy}. */
    public CastTarget withAlloy(@Nullable ResourceLocation alloy) {
        return new CastTarget(cast, isBasin, alloy);
    }

    public String key() {
        String key = isBasin ? KEY_BASIN : cast == null ? KEY_DEFAULT : BuiltInRegistries.ITEM.getKey(cast).toString();
        return alloy == null ? key : key + KEY_ALLOY + alloy;
    }

    public static CastTarget parse(String key) {
        int at = key.indexOf(KEY_ALLOY);
        if (at >= 0) {
            return parse(key.substring(0, at)).withAlloy(ResourceLocation.tryParse(key.substring(at + 1)));
        }
        if (key.equals(KEY_BASIN)) {
            return BASIN;
        }
        ResourceLocation id = key.equals(KEY_DEFAULT) ? null : ResourceLocation.tryParse(key);
        return id == null ? DEFAULT : of(BuiltInRegistries.ITEM.get(id));
    }
}
