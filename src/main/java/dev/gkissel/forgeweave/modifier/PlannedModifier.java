package dev.gkissel.forgeweave.modifier;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import io.netty.buffer.ByteBuf;

import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;

import dev.gkissel.forgeweave.api.modifier.Modifier;

/**
 * A modifier somebody wants on a tool that does not exist yet (issue #1562). {@code level} is the one
 * a player reads, so Haste 2 is 2 here and 100 in a {@link ModifierEntry}. A plan always asks for whole
 * levels, and keeps meaning the same thing if a pack changes how much a level costs.
 */
public record PlannedModifier(ResourceLocation id, int level) {
    /** Far past any real level. It only keeps a forged code from asking for two billion. */
    public static final int MAX_LEVEL = 9999;

    public static final Codec<PlannedModifier> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            ResourceLocation.CODEC.fieldOf("id").forGetter(PlannedModifier::id),
            Codec.intRange(1, MAX_LEVEL).fieldOf("level").forGetter(PlannedModifier::level))
            .apply(instance, PlannedModifier::new));

    public static final StreamCodec<ByteBuf, PlannedModifier> STREAM_CODEC = StreamCodec.composite(
            ResourceLocation.STREAM_CODEC, PlannedModifier::id,
            ByteBufCodecs.VAR_INT, PlannedModifier::level,
            PlannedModifier::new);

    public PlannedModifier {
        level = Math.clamp(level, 1, MAX_LEVEL);
    }

    /** The units a tool stores once this level is full, {@link Modifier#unitsPerLevel} per level. */
    public int units() {
        Modifier modifier = ForgeweaveModifiers.get(id);
        return level * (modifier == null ? 1 : Math.max(1, modifier.unitsPerLevel()));
    }
}
