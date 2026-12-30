package dev.gkissel.forgeweave.tool;

import java.util.List;
import java.util.Optional;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import io.netty.buffer.ByteBuf;

import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

import dev.gkissel.forgeweave.material.Material;

/**
 * An assembled armor piece's stat block (issue #678, M4-3; SCOPE.md D14), stored as
 * {@code forgeweave:armor_stats} the way a bow's ranged half is {@link LauncherStats}: a parallel
 * component, so {@code forgeweave:tool_stats} keeps its shape. The 1.20 clone's
 * {@code PlatingMaterialStats#apply} copies the plating's four numbers onto the piece. Since issue
 * #1481 that holds for a piece of one material, and in a mix every part has its own number:
 *
 * <ul>
 *   <li>the plating gives armor and durability;
 *   <li>the maille gives toughness and knockback resistance;
 *   <li>a heavy piece's large plate gives the extra 40% of armor.
 * </ul>
 *
 * <p>The maille and the large plate are measured against the plating ({@link #weigh}): a better one
 * counts in full, a worse one takes away a quarter of the difference.
 *
 * @param armor what the piece protects with, {@code kept} included; so are the next two
 * @param kept what a piece from before that rule keeps on top of it. Empty until the piece has been
 *     through {@link #keeping}, which is how an old piece is told from a new one: {@link #of} always
 *     fills it, so nothing built since can get a bonus.
 */
public record ArmorStats(float armor, float toughness, float knockbackResistance, int durability, Optional<Kept> kept) {

    /** How much of the difference to the plating a worse maille or large plate takes away. */
    public static final float WORSE_PART_SHARE = 0.25F;

    /** The fixed bonus of a piece the rule would have made weaker. A part swap drops it. */
    public record Kept(float armor, float toughness, float knockbackResistance) {

        public static final Kept NOTHING = new Kept(0.0F, 0.0F, 0.0F);

        static final Codec<Kept> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.FLOAT.optionalFieldOf("armor", 0.0F).forGetter(Kept::armor),
                Codec.FLOAT.optionalFieldOf("toughness", 0.0F).forGetter(Kept::toughness),
                Codec.FLOAT.optionalFieldOf("knockback_resistance", 0.0F).forGetter(Kept::knockbackResistance))
                .apply(instance, Kept::new));

        static final StreamCodec<ByteBuf, Kept> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.FLOAT, Kept::armor,
                ByteBufCodecs.FLOAT, Kept::toughness,
                ByteBufCodecs.FLOAT, Kept::knockbackResistance,
                Kept::new);
    }

    public static final Codec<ArmorStats> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.FLOAT.fieldOf("armor").forGetter(ArmorStats::armor),
            Codec.FLOAT.fieldOf("toughness").forGetter(ArmorStats::toughness),
            Codec.FLOAT.fieldOf("knockback_resistance").forGetter(ArmorStats::knockbackResistance),
            Codec.INT.fieldOf("durability").forGetter(ArmorStats::durability),
            Kept.CODEC.optionalFieldOf("kept").forGetter(ArmorStats::kept))
            .apply(instance, ArmorStats::new));

    public static final StreamCodec<ByteBuf, ArmorStats> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.FLOAT, ArmorStats::armor,
            ByteBufCodecs.FLOAT, ArmorStats::toughness,
            ByteBufCodecs.FLOAT, ArmorStats::knockbackResistance,
            ByteBufCodecs.VAR_INT, ArmorStats::durability,
            ByteBufCodecs.optional(Kept.STREAM_CODEC), ArmorStats::kept,
            ArmorStats::new);

    /** A block from before issue #1481, which is what a save without {@code kept} decodes to. */
    public ArmorStats(float armor, float toughness, float knockbackResistance, int durability) {
        this(armor, toughness, knockbackResistance, durability, Optional.empty());
    }

    /** This block with another armor value (#728: the overslime trait's build-time penalty). */
    public ArmorStats withArmor(float armor) {
        return new ArmorStats(armor, toughness, knockbackResistance, durability, kept);
    }

    /** This block, freshly built, with {@code bonus} on top. */
    public ArmorStats keeping(Kept bonus) {
        return new ArmorStats(armor + bonus.armor(), toughness + bonus.toughness(),
                knockbackResistance + bonus.knockbackResistance(), durability, Optional.of(bonus));
    }

    /**
     * The stats one set of part materials produces, or empty for an entry with no
     * {@link ToolConstants.Role#PLATING} slot (every tool).
     */
    public static Optional<ArmorStats> of(ToolConstants.Entry entry, List<Material> partMaterials) {
        return material(entry, partMaterials, ToolConstants.Role.PLATING).map(material -> {
            Material.PlatingPiece plating = piece(entry, material).orElseThrow(() -> ToolStats.noStats("plating"));
            float armor = plating.armor();
            float toughness = plating.toughness();
            float knockbackResistance = plating.knockbackResistance();
            Optional<Material> maille = material(entry, partMaterials, ToolConstants.Role.MAILLE);
            if (maille.isPresent()) {
                Material.PlatingPiece numbers = pieceOrNothing(entry, maille.get());
                toughness = weigh(toughness, numbers.toughness());
                knockbackResistance = weigh(knockbackResistance, numbers.knockbackResistance());
            }
            if (ToolConstants.isHeavy(entry.id())) {
                // The whole 1.4x first, so a piece of one material comes out exactly as it always has.
                float extra = material(entry, partMaterials, ToolConstants.Role.EXTRA)
                        .map(plate -> weigh(plating.armor(), pieceOrNothing(entry, plate).armor())).orElse(armor);
                armor = armor * ToolConstants.HEAVY_ARMOR_FACTOR
                        + (extra - armor) * (ToolConstants.HEAVY_ARMOR_FACTOR - 1.0F);
            }
            return new ArmorStats(armor, toughness, knockbackResistance, plating.durability(), Optional.of(Kept.NOTHING));
        });
    }

    /**
     * What a piece built before issue #1481 keeps: what the plating alone used to give, less what
     * {@link #of} gives now, wherever that is a loss. Read off the parts and not off the stack, so a
     * stored number nobody can explain never becomes a bonus. {@link Kept#NOTHING} if a datapack took the
     * plating's stats away, because a client screen asks this too and {@link #of} would throw.
     */
    public static Kept keptFromBefore(ToolConstants.Entry entry, List<Material> partMaterials) {
        Material.PlatingPiece plating = material(entry, partMaterials, ToolConstants.Role.PLATING)
                .flatMap(material -> piece(entry, material)).orElse(null);
        if (plating == null) {
            return Kept.NOTHING;
        }
        ArmorStats now = of(entry, partMaterials).orElseThrow();
        float armor = ToolConstants.isHeavy(entry.id()) ? plating.armor() * ToolConstants.HEAVY_ARMOR_FACTOR : plating.armor();
        return new Kept(Math.max(0.0F, armor - now.armor()), Math.max(0.0F, plating.toughness() - now.toughness()),
                Math.max(0.0F, plating.knockbackResistance() - now.knockbackResistance()));
    }

    /**
     * {@code value} as an attribute amount that adds up right over a set. Vanilla cuts the armor total down
     * to a whole number, and most decimals have no exact float: a heavy iron set's 2.8, 8.4, 7 and 2.8 make
     * 20.9999995 as floats, which counts as 20.
     *
     * <p>This takes the decimal the float stands for (five places) and rounds it up to a multiple of 2^-20.
     * Such multiples add up without error in any order, and each is less than a millionth over its decimal.
     * The plain decimal as a double is not enough: 4 + 9.2 + 7.6 + 4.2 still ends up just under 25.
     */
    public static double attributeAmount(float value) {
        double decimal = Math.round(value * 100_000.0) / 100_000.0;
        return Math.ceil(decimal * 0x1p20) / 0x1p20;
    }

    /** What a number of the maille or the large plate is worth beside the plating's own. */
    static float weigh(float plating, float other) {
        return other >= plating ? other : plating - (plating - other) * WORSE_PART_SHARE;
    }

    /**
     * {@link #piece}, with all zeros for a material that makes no plating. A heavy piece reads its light
     * piece's row (#735).
     */
    public static Material.PlatingPiece pieceOrNothing(ToolConstants.Entry entry, Material material) {
        return piece(entry, material).orElse(NO_PLATING);
    }

    private static final Material.PlatingPiece NO_PLATING = new Material.PlatingPiece(0, 0.0F, 0.0F, 0.0F);

    /** {@code material}'s own numbers for the piece {@code entry} builds, if it makes plating. */
    public static Optional<Material.PlatingPiece> piece(ToolConstants.Entry entry, Material material) {
        String id = ToolConstants.isHeavy(entry.id())
                ? entry.id().substring(ToolConstants.HEAVY_PREFIX.length()) : entry.id();
        return material.plating().map(plating -> switch (id) {
            case "helmet" -> plating.helmet();
            case "chestplate" -> plating.chestplate();
            case "leggings" -> plating.leggings();
            case "boots" -> plating.boots();
            default -> throw new IllegalArgumentException(entry.id() + " is not an armor piece");
        });
    }

    /** The material in {@code entry}'s first slot with {@code role}. */
    private static Optional<Material> material(ToolConstants.Entry entry, List<Material> partMaterials, ToolConstants.Role role) {
        for (int i = 0; i < entry.parts().size(); i++) {
            if (entry.parts().get(i).role() == role) {
                return Optional.of(partMaterials.get(i));
            }
        }
        return Optional.empty();
    }
}
