package dev.gkissel.forgeweave.caster;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;

import dev.gkissel.forgeweave.Forgeweave;

/**
 * The one line that says what a Caster is doing, or why it isn't.
 *
 * @param product what it is casting and how many, empty when it casts nothing right now
 */
public record CasterStatus(Component text, Level level, Component product) {
    /** How good the news is, which decides the colour. */
    public enum Level {
        IDLE(0xA0A0A0), WORKING(0x7BFF7B), WAITING(0xFFD860), STOPPED(0xFF7070);

        private final int color;

        Level(int color) {
            this.color = color;
        }

        public int color() {
            return color;
        }
    }

    private static final String PREFIX = "gui.forgeweave.seared_caster.status.";
    private static final String CAST_PREFIX = "gui.forgeweave.seared_caster.cast.";

    public static final CasterStatus NONE = new CasterStatus(Component.empty(), Level.IDLE, Component.empty());

    public static final StreamCodec<RegistryFriendlyByteBuf, CasterStatus> STREAM_CODEC = StreamCodec.composite(
            ComponentSerialization.STREAM_CODEC, CasterStatus::text,
            ByteBufCodecs.VAR_INT.map(index -> Level.values()[index], Level::ordinal), CasterStatus::level,
            ComponentSerialization.STREAM_CODEC, CasterStatus::product,
            CasterStatus::new);

    /** "Ingot" for an Ingot Cast. A cast from another mod goes by its whole name. */
    public static MutableComponent castName(Item cast) {
        Identifier id = BuiltInRegistries.ITEM.getKey(cast);
        return id.getNamespace().equals(Forgeweave.MODID) ? Component.translatable(CAST_PREFIX + id.getPath())
                : cast.getName(cast.getDefaultInstance()).copy();
    }

    public static CasterStatus idle(String key, Object... args) {
        return new CasterStatus(Component.translatable(PREFIX + key, args), Level.IDLE, Component.empty());
    }

    /** {@code count} of {@code item} on the way. */
    public static CasterStatus working(String key, int count, Component item) {
        Component product = Component.translatable(PREFIX + "product", count, item);
        return new CasterStatus(Component.translatable(PREFIX + key, product), Level.WORKING, product);
    }

    public static CasterStatus melting(Component item) {
        return new CasterStatus(Component.translatable(PREFIX + "melting", item), Level.WORKING, Component.empty());
    }

    public static CasterStatus waiting(String key, Object... args) {
        return new CasterStatus(Component.translatable(PREFIX + key, args), Level.WAITING, Component.empty());
    }

    public static CasterStatus stopped(String key, Object... args) {
        return new CasterStatus(Component.translatable(PREFIX + key, args), Level.STOPPED, Component.empty());
    }
}
