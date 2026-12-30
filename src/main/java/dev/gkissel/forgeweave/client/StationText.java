package dev.gkissel.forgeweave.client;

import java.awt.Color;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.ArrayList;
import java.util.Collections;
import java.util.DoubleSummaryStatistics;
import java.util.List;
import java.util.function.Function;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.function.ToDoubleFunction;
import java.util.stream.Stream;

import javax.annotation.Nullable;

import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentUtils;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;

import dev.gkissel.forgeweave.api.modifier.Modifier;
import dev.gkissel.forgeweave.api.trait.Trait;
import dev.gkissel.forgeweave.item.AmmoToolItem;
import dev.gkissel.forgeweave.item.BowItem;
import dev.gkissel.forgeweave.item.ForgeweaveDataComponents;
import dev.gkissel.forgeweave.item.ForgeweaveItems;
import dev.gkissel.forgeweave.item.PartItem;
import dev.gkissel.forgeweave.item.PlateShieldItem;
import dev.gkissel.forgeweave.item.ToolItem;
import dev.gkissel.forgeweave.material.Material;
import dev.gkissel.forgeweave.material.MaterialDisplay;
import dev.gkissel.forgeweave.menu.ToolAssemblyRecipes;
import dev.gkissel.forgeweave.modifier.ForgeweaveModifiers;
import dev.gkissel.forgeweave.modifier.ModifierApplication;
import dev.gkissel.forgeweave.modifier.ModifierEntry;
import dev.gkissel.forgeweave.modifier.ModifierReplacement;
import dev.gkissel.forgeweave.tool.ArmorStats;
import dev.gkissel.forgeweave.tool.LauncherStats;
import dev.gkissel.forgeweave.tool.ToolConstants;
import dev.gkissel.forgeweave.tool.ToolMaterials;
import dev.gkissel.forgeweave.tool.ToolStats;
import dev.gkissel.forgeweave.trait.ForgeweaveTraits;
import dev.gkissel.forgeweave.trait.TraitFamilies;
import dev.gkissel.forgeweave.trait.TraitSides;

/**
 * The lines the stations' info panels and the part/tool item tooltips show, and the one place stat
 * text gets its colour (issues #47 and #64). Everything here is a read of data that already exists
 * on the stack or in the material registry -- an assembled tool carries its {@link ToolStats.Stats},
 * its {@link ToolMaterials} and its trait ids as data components written at assembly time -- so no
 * stat formula is restated: {@code ToolStats} stays the only place that computes them, and this is
 * only how they are worded and coloured.
 *
 * <p>Trait names and descriptions come from the {@code trait.<namespace>.<path>.name}/{@code
 * .description} keys {@code ForgeweaveLanguageProvider} already ships (issue #12), keyed by the ids
 * on the stack, so an unknown id from a datapack material degrades to a visible untranslated key
 * rather than to nothing at all.
 *
 * <h2>Colours (issue #64, NOTICE.md)</h2>
 *
 * <p>Upstream 1.12 gives each stat its own colour and leaves the label uncoloured
 * ({@code library/materials/HeadMaterialStats#COLOR_*} and friends, applied by
 * {@code AbstractMaterialStats#formatNumber}); durability instead uses
 * {@code CustomFontColor#valueToColorCode}'s red-to-green ramp so a worn tool reads as worn, and
 * trait names take the granting material's own colour. Those constants and that ramp live here
 * only, and {@code ToolTooltip}/{@code PartItem} read them from here rather than restating them.
 *
 * <p>ponytail: this class sits in the {@code client} package because that is where its only original
 * callers were, but it deliberately touches <em>no</em> {@code net.minecraft.client} type -- item
 * tooltips are built on both sides and read it too. Keep it that way.
 */
public final class StationText {
    /** Upstream {@code HeadMaterialStats#COLOR_Durability} -- {@code valueToColorCode(1f)}. */
    public static final TextColor DURABILITY_COLOR = durabilityColor(1.0F);
    /** Upstream {@code HeadMaterialStats#COLOR_Speed} (120, 160, 205). */
    public static final TextColor SPEED_COLOR = TextColor.fromRgb(0x78A0CD);
    /** Upstream {@code HeadMaterialStats#COLOR_Attack} (215, 100, 100). */
    public static final TextColor ATTACK_COLOR = TextColor.fromRgb(0xD76464);
    /** Upstream {@code HandleMaterialStats#COLOR_Modifier} (185, 185, 90), shared by the bowstring row. */
    public static final TextColor MODIFIER_COLOR = TextColor.fromRgb(0xB9B95A);
    /** Upstream {@code BowMaterialStats#COLOR_Drawspeed} (128, 128, 128). */
    public static final TextColor DRAWSPEED_COLOR = TextColor.fromRgb(0x808080);
    /** Upstream {@code BowMaterialStats#COLOR_Range} (140, 175, 175). */
    public static final TextColor RANGE_COLOR = TextColor.fromRgb(0x8CAFAF);
    /** Upstream {@code BowMaterialStats#COLOR_Damage} (155, 80, 65). */
    public static final TextColor BOW_DAMAGE_COLOR = TextColor.fromRgb(0x9B5041);
    /** Upstream {@code FletchingMaterialStats#COLOR_Accuracy} (205, 170, 205). */
    public static final TextColor ACCURACY_COLOR = TextColor.fromRgb(0xCDAACD);

    /** The 1.20 clone's {@code ToolStats#ARMOR}/{@code ARMOR_TOUGHNESS}/{@code KNOCKBACK_RESISTANCE} colour, {@code 0x8547CC} (issue #678). */
    public static final TextColor ARMOR_COLOR = TextColor.fromRgb(0x8547CC);
    /** #728: the overslime row, {@code ForgeweaveTraits#OVERSLIME_BAR_COLOR}. */
    public static final TextColor OVERSLIME_COLOR = TextColor.fromRgb(ForgeweaveTraits.OVERSLIME_BAR_COLOR);
    /** #830: the energy-buffer row -- Forge Energy's own conventional orange. */
    public static final TextColor ENERGY_COLOR = TextColor.fromRgb(0xEE7621);

    /** Trailing-zero-free numbers, so 1.0 reads "1" and 1.25 reads "1.25" (upstream's {@code Util.df}). */
    private static final DecimalFormat FORMAT =
            new DecimalFormat("#.##", DecimalFormatSymbols.getInstance(Locale.ROOT));

    /** Whole-percent bonuses, upstream's {@code Util.dfPercent} -- see {@link #formatPercent}. */
    private static final DecimalFormat PERCENT =
            new DecimalFormat("#%", DecimalFormatSymbols.getInstance(Locale.ROOT));

    /**
     * Durability, mining speed and attack damage of an assembled tool, in upstream's order and with
     * its Modifiers applied ({@code ForgeweaveModifiers#effectiveStats}) -- the panel shows what the
     * tool actually does, not what its materials alone would have given it.
     *
     * <p>This is upstream's own {@code ToolCore#getInformation} list: {@code GuiToolStation#updateGUI}
     * fills its tool panel with {@code tool.getInformation(toolStack)}, the same call the item
     * tooltip makes. Hence the mining-speed row being an {@code else} (M3.5 #401) -- upstream gates
     * it on {@code hasCategory(Category.HARVEST)}, which a launcher never has.
     */
    public static List<Component> toolStats(ItemStack tool) {
        if (tool.get(ForgeweaveDataComponents.ARMOR_STATS.get()) != null) {
            return armorStats(tool);
        }
        ToolStats.Stats stats = ForgeweaveModifiers.effectiveStats(tool);
        if (stats == null) {
            return List.of();
        }
        int remaining = stats.durability() - tool.getDamageValue();
        List<Component> lines = new ArrayList<>();
        lines.add(tool.getItem() instanceof AmmoToolItem ? ammoStat(tool) : durabilityStat(remaining, stats.durability()));
        if (tool.getItem() instanceof BowItem bow) {
            // M3.5 #394/#401: upstream's LAUNCHER block, and it *replaces* the harvest one -- see
            // ToolTooltip#append, which reads the same gate for the item tooltip.
            lines.addAll(launcherStats(tool, bow));
        } else if (tool.getItem() instanceof PlateShieldItem) {
            lines.add(recoveryStat(tool)); // #1261: a shield neither mines nor attacks.
            return List.copyOf(lines);
        } else {
            lines.add(stat("mining_speed", stats.miningSpeed(), SPEED_COLOR));
        }
        if (tool.getItem() instanceof BowItem) {
            // #1600: what modifiers add to a launcher's attack is in its Trait Damage, not in its melee hit.
            stats = tool.get(ForgeweaveDataComponents.TOOL_STATS.get());
        }
        lines.add(stat("attack_damage", stats.attackDamage(), ATTACK_COLOR));
        // #1338: the finished tool's real attacks per second. A bow's launcher block replaces it.
        if (!(tool.getItem() instanceof BowItem) && tool.getItem() instanceof ToolItem item) {
            float attacksPerSecond = item.attacksPerSecond(tool);
            if (attacksPerSecond > 0.0F) {
                lines.add(stat("attack_speed_total", attacksPerSecond, ATTACK_COLOR));
            }
        }
        if (stats.attackSpeed() > 0.0F) {
            lines.add(stat("attack_speed", stats.attackSpeed(), ATTACK_COLOR));
        }
        return List.copyOf(lines);
    }

    /** A shield's second stat (issue #1261): how many seconds an axe or a warden keeps it down. */
    public static Component recoveryStat(ItemStack shield) {
        return stat("recovery", PlateShieldItem.recoveryTicks(shield) / 20.0F, ARMOR_COLOR);
    }

    /**
     * An assembled armor piece's four stats (issue #678, SCOPE.md D14), the 1.20 clone's
     * {@code PlatingMaterialStats#getLocalizedInfo} order: durability, armor, toughness, knockback
     * resistance -- the last shown x10 as upstream does ("as vanilla multiplies toughness by 10
     * for display"). Shared by the station panel and the piece's own tooltip. What the piece's modifiers
     * add is in the number (issue #1352), as it is for a tool's stats and for durability here.
     */
    public static List<Component> armorStats(ItemStack piece) {
        ArmorStats stats = piece.get(ForgeweaveDataComponents.ARMOR_STATS.get());
        if (stats == null) {
            return List.of();
        }
        List<Component> lines = new ArrayList<>(List.of(
                durabilityStat(piece.getMaxDamage() - piece.getDamageValue(), piece.getMaxDamage()),
                stat("armor", worn(stats.armor() + ForgeweaveModifiers.armorBonus(piece)), ARMOR_COLOR),
                stat("toughness", worn(stats.toughness() + ForgeweaveModifiers.armorToughnessBonus(piece)), ARMOR_COLOR),
                stat("knockback_resistance",
                        worn(stats.knockbackResistance() + ForgeweaveModifiers.knockbackResistanceBonus(piece)) * 10, ARMOR_COLOR)));
        // #728: the clone shows the pool in the modifier's name ("Overslime 12 / 50"); here it is one
        // more stat row, in the bar's own light blue, only on a piece that has the trait.
        int capacity = ForgeweaveTraits.overslimeCapacity(piece);
        if (capacity > 0) {
            Component value = Component.literal(formatNumber(ForgeweaveTraits.overslime(piece)))
                    .withStyle(Style.EMPTY.withColor(OVERSLIME_COLOR))
                    .append(Component.literal("/").withStyle(ChatFormatting.GRAY))
                    .append(Component.literal(formatNumber(capacity)).withStyle(Style.EMPTY.withColor(OVERSLIME_COLOR)));
            lines.add(withHover(Component.translatable("gui.forgeweave.stat.overslime", value),
                    Component.translatable("gui.forgeweave.stat.overslime.desc")));
        }
        keptValues(stats.kept().orElse(ArmorStats.Kept.NOTHING)).ifPresent(values -> lines.add(withHover(
                Component.translatable("gui.forgeweave.armor_part.kept", values).withStyle(ChatFormatting.GOLD),
                Component.translatable("gui.forgeweave.armor_part.kept.desc"))));
        return lines;
    }

    /** The number the worn piece really gives, so 3.425 does not read 3.42 here and 3.43 in vanilla's lines. */
    static float worn(float value) {
        return (float) ArmorStats.attributeAmount(value);
    }

    /** "+0.75 toughness, +0.25 knockback resistance", or empty when there is nothing to show. */
    private static Optional<Component> keptValues(ArmorStats.Kept kept) {
        List<Component> values = new ArrayList<>();
        keptValue(values, "armor", kept.armor());
        keptValue(values, "toughness", kept.toughness());
        keptValue(values, "knockback_resistance", kept.knockbackResistance() * 10); // x10 like the stat itself
        return values.isEmpty() ? Optional.empty() : Optional.of(ComponentUtils.formatList(values, Component.literal(", ")));
    }

    private static void keptValue(List<Component> values, String key, float value) {
        String number = formatNumber(value);
        if (!number.equals("0")) {
            values.add(Component.translatable("gui.forgeweave.armor_part.kept." + key, number));
        }
    }

    /**
     * The warning for a part swap that is loaded but not taken yet: {@code before} is an old piece with
     * a kept bonus ({@link ArmorStats.Kept}) and {@code after} the same piece with another part, which
     * no longer has it. Empty for any other pair.
     */
    public static Optional<Component> swapWarning(@Nullable HolderLookup.Provider registries, ItemStack before, ItemStack after) {
        ToolMaterials old = before.get(ForgeweaveDataComponents.TOOL_MATERIALS.get());
        if (registries == null || old == null || !before.is(after.getItem())
                || old.equals(after.get(ForgeweaveDataComponents.TOOL_MATERIALS.get()))) {
            return Optional.empty();
        }
        return keptValues(ToolAssemblyRecipes.keptBonus(registries, before)).map(values ->
                Component.translatable("gui.forgeweave.armor_part.kept.swap", values).withStyle(ChatFormatting.RED));
    }

    /**
     * One warning for each old part a loaded swap would use up, because {@code before} is damaged
     * ({@link ToolAssemblyRecipes#usedUpParts}) or because the part came with a converted item.
     */
    public static List<Component> usedUpPartWarnings(ItemStack before, ItemStack after) {
        return Stream.concat(
                        ToolAssemblyRecipes.usedUpParts(before, after).stream()
                                .map(part -> Component.translatable("gui.forgeweave.exchange.used_up", part.getHoverName())),
                        ToolAssemblyRecipes.usedUpConvertedParts(before, after).stream()
                                .map(part -> Component.translatable("gui.forgeweave.exchange.converted", part.getHoverName())))
                .<Component>map(warning -> warning.withStyle(ChatFormatting.RED))
                .toList();
    }

    /**
     * An assembled bow's ranged stats (M3.5 #394), upstream {@code ToolCore#getInformation}'s
     * {@code Category.LAUNCHER} block: draw speed shown as seconds to full draw
     * ({@code TooltipBuilder#addDrawSpeed}: {@code drawTime / (20 * drawSpeed)}), the range
     * multiplier, the bonus damage. Empty for a stack with no launcher stats.
     *
     * <p>The draw speed is {@link BowItem#drawSpeed}, not the stored {@link LauncherStats#drawSpeed}
     * the limbs gave (issue #424 -- M3.5-5's open question, answered): upstream's
     * {@code addDrawSpeed} reads {@code ProjectileLauncherNBT#drawSpeed}, which
     * {@code ModHaste#applyEffect} and {@code TraitLightweight#applyEffect} have already scaled in
     * place by the time any tooltip is built, so upstream's line does show the boost. Forgeweave
     * scales on read instead (ADR-0004: a modifier is a pure function of the tool's components), so
     * the display has to ask for the scaled number to say the same thing. Nothing shows the raw stat
     * any more -- the part's own limb line ({@link #bowStats}) is where a material's contribution is
     * read.
     */
    public static List<Component> launcherStats(ItemStack tool, BowItem bow) {
        LauncherStats launcher = BowItem.launcherStats(tool);
        if (launcher == null) {
            return List.of();
        }
        List<Component> lines = new ArrayList<>(List.of(
                stat("drawspeed", bow.drawTime() / (20.0F * bow.drawSpeed(tool)), DRAWSPEED_COLOR),
                stat("range", launcher.range(), RANGE_COLOR),
                stat("bonus_damage", launcher.bonusDamage(), BOW_DAMAGE_COLOR)));
        float shotDamage = bow.shotDamage(tool);
        if (shotDamage != 0.0F) {
            lines.add(stat("trait_damage", shotDamage, BOW_DAMAGE_COLOR)); // #1600
        }
        return lines;
    }

    /**
     * What one modifier on this tool adds beyond its own description -- upstream
     * {@code IModifier#getExtraInfo}, collected by {@code TooltipBuilder#addModifierInfo}. The lines
     * themselves are {@link ForgeweaveModifiers#extraInfo}, next to the constants they report;
     * this is only the display layer's name for it (issue #424 shipped it as haste's line alone,
     * parity audit T26/issue #457 filled in the other seven).
     *
     * <p>Deviation from 1.12, deliberate and unchanged since #424: upstream lists these as their own
     * rows in the tool info panel ({@code ToolCore#getInformation(stack, true)}, the station panel
     * only). Forgeweave already carries every per-modifier detail on the modifier row's own hover
     * (issue #258), so the lines go there rather than adding a second place to look.
     */
    public static List<Component> modifierExtraInfo(ItemStack tool, ModifierEntry entry) {
        return ForgeweaveModifiers.extraInfo(tool, entry);
    }

    /**
     * The Modifiers on an assembled tool and the slots it has left, for the Tool Station's second
     * info panel. Names come from {@code modifier.<namespace>.<path>.name}, keyed by the ids on the
     * stack exactly as trait lines are, so an id this version doesn't implement still shows up
     * (as a visible untranslated key) rather than vanishing.
     *
     * <p>Since parity audit T26 (issue #457) each row takes the modifier's own colour
     * ({@link ForgeweaveModifiers#color}, upstream's {@code ModifierNBT#getColorString}) instead of
     * the one shared {@link #MODIFIER_COLOR}, and a modifier with a name for its current level uses
     * that name in place of {@code Name + numeral} ({@link ModifierApplication#displayName}).
     */
    public static List<Component> toolModifiers(ItemStack tool) {
        return toolModifiers(tool, StationText::modifierName);
    }

    /** {@link #toolModifiers(ItemStack)} with each modifier called what {@code name} says. */
    static List<Component> toolModifiers(ItemStack tool, Function<ModifierEntry, MutableComponent> name) {
        List<Component> lines = new ArrayList<>();
        for (ModifierEntry entry : ForgeweaveModifiers.of(tool)) {
            MutableComponent line = name.apply(entry)
                    .withStyle(Style.EMPTY.withColor(ForgeweaveModifiers.color(entry.id())));
            MutableComponent description = ModifierApplication.description(entry.id()).copy();
            for (Component extra : modifierExtraInfo(tool, entry)) {
                description.append("\n").append(extra);
            }
            lines.add(withHover(line, description));
        }
        lines.add(Component.translatable("gui.forgeweave.tool_station.modifier_slots",
                ForgeweaveModifiers.freeSlots(tool)).withStyle(ChatFormatting.GRAY));
        return List.copyOf(lines);
    }

    /**
     * What taking {@code after} costs the piece that went in (issue #1498): the modifiers its new one
     * takes the place of, by name, and what comes back. Empty when nothing is replaced.
     */
    public static List<Component> replacedModifiers(ItemStack before, ItemStack after) {
        List<ModifierEntry> lost = ModifierReplacement.lost(before, after);
        if (lost.isEmpty()) {
            return List.of();
        }
        MutableComponent names = Component.empty();
        for (ModifierEntry entry : lost) {
            names.append(names.getSiblings().isEmpty() ? "" : ", ").append(modifierName(entry)
                    .withStyle(Style.EMPTY.withColor(ForgeweaveModifiers.color(entry.id()))));
        }
        return List.of(
                Component.translatable("gui.forgeweave.tool_station.takes_off", names).withStyle(ChatFormatting.RED),
                Component.translatable("gui.forgeweave.tool_station.takes_off.slots").withStyle(ChatFormatting.GRAY));
    }

    /**
     * {@code Haste II} / {@code Haster} -- the modifier's display name for its current level,
     * upstream's {@code Modifier#getLeveledTooltip}: the leveled name where one exists, otherwise
     * the plain name plus vanilla's roman numeral once past level 1. Shared by the station panel and
     * the item tooltip so the two never disagree.
     */
    public static MutableComponent modifierName(ModifierEntry entry) {
        return ModifierApplication.displayName(entry.id(),
                ForgeweaveModifiers.displayLevel(entry.id(), entry.level()));
    }

    /** The materials an assembled tool is made of, each in its own tint (two or three -- #155). */
    public static List<Component> toolMaterials(@Nullable HolderLookup.Provider registries, ToolMaterials materials) {
        return materials.all().stream().map(id -> (Component) MaterialDisplay.name(registries, id)).toList();
    }

    /**
     * What one part of an armor piece gives, in a few words (issue #1481). The station, the planner, the
     * tooltips and the book all show this line, so they cannot disagree. Its hover has the rule for a
     * maille or a large plate that is better or worse than the plating.
     */
    public static Component armorPartRole(ToolConstants.Role role) {
        String key = "gui.forgeweave.armor_part." + switch (role) {
            case PLATING -> "plating";
            case MAILLE -> "maille";
            default -> "large_plate";
        };
        MutableComponent description = Component.translatable(key + ".desc", percent(ToolConstants.HEAVY_ARMOR_FACTOR - 1.0F));
        if (role != ToolConstants.Role.PLATING) {
            description.append(" ").append(armorPartRule());
        }
        return withHover(Component.translatable(key).withStyle(ChatFormatting.GRAY), description);
    }

    /** The one sentence behind every mixed piece ({@code ArmorStats#weigh}). */
    public static Component armorPartRule() {
        return Component.translatable("gui.forgeweave.armor_part.rule", percent(ArmorStats.WORSE_PART_SHARE))
                .withStyle(ChatFormatting.GRAY);
    }

    private static String percent(float share) {
        return String.valueOf(Math.round(share * 100));
    }

    /**
     * The numbers {@code material} has for one slot of an armor piece: all four for a plating, toughness
     * and knockback resistance for a maille, the extra armor for a large plate. A material that makes no
     * plating has none of the last three, so they read 0.
     */
    public static List<Component> armorPartStats(ToolConstants.Entry entry, ToolConstants.Role role, Material material) {
        Material.PlatingPiece numbers = ArmorStats.pieceOrNothing(entry, material);
        return switch (role) {
            case PLATING -> platingStats(numbers);
            case MAILLE -> List.of(stat("toughness", numbers.toughness(), ARMOR_COLOR),
                    stat("knockback_resistance", numbers.knockbackResistance() * 10, ARMOR_COLOR));
            default -> List.of(stat("extra_armor", extraArmor(numbers), ARMOR_COLOR));
        };
    }

    private static float extraArmor(Material.PlatingPiece piece) {
        return piece.armor() * (ToolConstants.HEAVY_ARMOR_FACTOR - 1.0F);
    }

    /** "Worse than the plating, ..." if that is what the part in {@code slot} is, for any of its numbers. */
    public static Optional<Component> worseThanPlating(ToolConstants.Entry entry, int slot, Material part, Material plating) {
        Material.PlatingPiece own = ArmorStats.pieceOrNothing(entry, part);
        Material.PlatingPiece base = ArmorStats.pieceOrNothing(entry, plating);
        boolean worse = switch (entry.parts().get(slot).role()) {
            case MAILLE -> own.toughness() < base.toughness() || own.knockbackResistance() < base.knockbackResistance();
            case EXTRA -> own.armor() < base.armor();
            default -> false;
        };
        return worse ? Optional.of(Component.translatable("gui.forgeweave.armor_part.worse",
                percent(ArmorStats.WORSE_PART_SHARE)).withStyle(ChatFormatting.GRAY)) : Optional.empty();
    }

    /** A loose maille's numbers, which are the same for every piece of nearly every material. */
    public static List<Component> mailleStats(Material material) {
        return List.of(acrossPieces("toughness", material, Material.PlatingPiece::toughness, ARMOR_COLOR),
                acrossPieces("knockback_resistance", material, piece -> piece.knockbackResistance() * 10, ARMOR_COLOR));
    }

    /** What the platings of {@code material} give, from the weakest piece to the strongest, while no piece is picked. */
    private static List<Component> platingRange(Material material) {
        return material.plating().isEmpty() ? List.of()
                : List.of(acrossPieces("durability", material, Material.PlatingPiece::durability, DURABILITY_COLOR),
                        acrossPieces("armor", material, Material.PlatingPiece::armor, ARMOR_COLOR));
    }

    /** A loose large plate's extra armor, from the piece that gets the least to the one that gets the most. */
    public static Component largePlateStat(Material material) {
        return acrossPieces("extra_armor", material, StationText::extraArmor, ARMOR_COLOR);
    }

    private static Component acrossPieces(String key, Material material, ToDoubleFunction<Material.PlatingPiece> number,
            TextColor color) {
        DoubleSummaryStatistics values = ToolConstants.ARMOR.stream()
                .mapToDouble(entry -> number.applyAsDouble(ArmorStats.pieceOrNothing(entry, material))).summaryStatistics();
        String least = formatNumber((float) values.getMin());
        String most = formatNumber((float) values.getMax());
        if (least.equals(most)) {
            return stat(key, (float) values.getMax(), color);
        }
        return withHover(Component.translatable("gui.forgeweave.stat." + key,
                Component.translatable("gui.forgeweave.stat.from_to", least, most).withStyle(Style.EMPTY.withColor(color))),
                Component.translatable("gui.forgeweave.stat." + key + ".desc"));
    }

    /**
     * An armor piece's parts for an info panel: the part with its material, what it gives, and a note if
     * it is worse than the plating. Empty for anything that is not an armor piece.
     */
    public static List<Component> armorParts(@Nullable HolderLookup.Provider registries, ItemStack piece) {
        ToolMaterials materials = piece.get(ForgeweaveDataComponents.TOOL_MATERIALS.get());
        ToolAssemblyRecipes.Entry entry = ToolAssemblyRecipes.entryFor(piece).orElse(null);
        if (materials == null || entry == null || entry.constants().category() != ToolConstants.Category.ARMOR
                || materials.all().size() < entry.slotCount()) {
            return List.of();
        }
        List<Component> lines = new ArrayList<>();
        Optional<Material> plating = MaterialDisplay.lookup(registries, materials.all().getFirst());
        for (int i = 0; i < entry.slotCount(); i++) {
            int slot = i;
            lines.add(Component.translatable("gui.forgeweave.armor_part.row", new ItemStack(entry.part(slot)).getHoverName(),
                    MaterialDisplay.name(registries, materials.all().get(slot))));
            lines.add(armorPartRole(entry.constants().parts().get(slot).role()));
            plating.flatMap(base -> MaterialDisplay.lookup(registries, materials.all().get(slot))
                    .flatMap(part -> worseThanPlating(entry.constants(), slot, part, base))).ifPresent(lines::add);
        }
        return lines;
    }

    /**
     * What the trait list of an armor piece does not say by itself: a trait two parts give counts once,
     * and one that only works on tools does nothing here. Empty for a tool.
     */
    public static List<Component> armorTraitNotes(@Nullable HolderLookup.Provider registries, ItemStack piece) {
        if (registries == null || piece.get(ForgeweaveDataComponents.ARMOR_STATS.get()) == null) {
            return List.of();
        }
        List<Component> notes = new ArrayList<>();
        Map<ResourceLocation, Integer> parts = ToolAssemblyRecipes.partsPerTrait(registries, piece);
        for (ResourceLocation id : traitIdsOf(piece)) {
            if (TraitSides.idleOnArmor(id)) {
                notes.add(idleOnArmor(id));
            } else if (parts.getOrDefault(id, 0) > 1) {
                notes.add(Component.translatable("gui.forgeweave.trait.repeated", TraitFamilies.name(id), parts.get(id))
                        .withStyle(ChatFormatting.GRAY));
            }
        }
        return notes;
    }

    /** "Stonebound does nothing on armor", for a trait {@link TraitSides#idleOnArmor} knows. */
    public static Component idleOnArmor(ResourceLocation id) {
        return Component.translatable("gui.forgeweave.trait.idle_on_armor", TraitFamilies.name(id))
                .withStyle(ChatFormatting.GRAY);
    }

    /**
     * What a loose large plate gives heavy armor: a heading, what it is for, then its armor traits.
     * {@code detailed} adds its extra armor and the rule. Empty for every other part.
     */
    public static List<Component> inHeavyArmor(PartItem part, Material material, boolean detailed) {
        if (part != ForgeweaveItems.PART_LARGE_PLATE.get()) {
            return List.of();
        }
        List<Component> lines = new ArrayList<>();
        lines.add(Component.translatable("gui.forgeweave.armor_part.in_heavy_armor").withStyle(ChatFormatting.UNDERLINE));
        lines.add(armorPartRole(ToolConstants.Role.EXTRA));
        if (detailed) {
            lines.add(largePlateStat(material));
            lines.add(armorPartRule());
        }
        lines.addAll(armorSlotTraits(material.color(), ToolAssemblyRecipes.largePlateTraits(part, material)));
        return lines;
    }

    /** Traits given by a part in an armor slot, with a note in place of each one that does nothing there. */
    public static List<Component> armorSlotTraits(@Nullable TextColor color, List<ResourceLocation> traits) {
        return traits.stream().map(id -> TraitSides.idleOnArmor(id)
                ? idleOnArmor(id) : traitLine(color, id, ItemStack.EMPTY)).toList();
    }

    /**
     * What one material contributes, whichever part it ends up in (the Part Builder's info panel),
     * grouped as upstream's {@code GuiPartBuilder#setDisplayForMaterial} groups it: one underlined
     * heading per stat type, its stats under it, and a blank line between groups (with no trailing
     * one). Issue #376 -- this used to be all six stats run together with nothing to read them by.
     *
     * <p>Contains {@code null} spacers, which is what {@link InfoPanel} wants and what any other
     * caller has to cope with; the three group accessors below are the flat alternative.
     */
    public static List<Component> materialStats(Material material) {
        return materialStats(material, null);
    }

    /**
     * {@link #materialStats(Material)} with the block of a loaded armor {@code part} first and with its own
     * numbers. It used to come last or, for a plating, not at all, so a player with obsidian and a
     * chestplate pattern read about heads and handles and nothing about armor.
     */
    public static List<Component> materialStats(Material material, @Nullable PartItem part) {
        PartItem.Kind first = part == null ? PartItem.Kind.NONE : part.kind();
        List<Component> lines = new ArrayList<>();
        if (first == PartItem.Kind.PLATING || first == PartItem.Kind.MAILLE) {
            statGroup(lines, first.name().toLowerCase(Locale.ROOT), material.hasStatsFor(first) ? part.stats(material) : List.of());
        }
        statGroup(lines, "head", headStats(material));
        statGroup(lines, "handle", handleStats(material));
        statGroup(lines, "extra", extraStats(material));
        statGroup(lines, "bow", bowStats(material));
        statGroup(lines, "bowstring", bowstringStats(material));
        statGroup(lines, "shaft", shaftStats(material));
        statGroup(lines, "fletching", fletchingStats(material));
        if (first != PartItem.Kind.PLATING) {
            statGroup(lines, "plating", platingRange(material));
        }
        if (first != PartItem.Kind.MAILLE) {
            statGroup(lines, "maille", material.maille() ? mailleStats(material) : List.of());
        }
        if (!lines.isEmpty()) {
            lines.remove(lines.size() - 1); // upstream drops the last group's trailing spacer
        }
        // Not List.copyOf: that rejects the null spacers this list is made of.
        return Collections.unmodifiableList(lines);
    }

    /**
     * The heading key is issue #379's {@code tooltip.forgeweave.stat_type.*}, not a second family of
     * its own: both surfaces are upstream's one {@code stat.<type>.name}, so a part's item tooltip
     * and the Part Builder's panel cannot end up calling the same stat block different things.
     */
    private static void statGroup(List<Component> lines, String key, List<Component> stats) {
        // Issue #392: a material only carries some of the blocks (a bowstring material has nothing
        // but its bowstring), and a heading over nothing is worse than no heading.
        if (stats.isEmpty()) {
            return;
        }
        lines.add(Component.translatable("tooltip.forgeweave.stat_type." + key).withStyle(ChatFormatting.UNDERLINE));
        lines.addAll(stats);
        lines.add(null); // spacer
    }

    /** What a head part of this material contributes: the durability pool, mining speed and attack. */
    public static List<Component> headStats(Material material) {
        return material.head().<List<Component>>map(head -> {
            List<Component> lines = new ArrayList<>(List.of(
                    stat("durability", head.durability(), DURABILITY_COLOR),
                    stat("mining_speed", head.miningSpeed(), SPEED_COLOR),
                    stat("attack_damage", head.attackDamage(), ATTACK_COLOR)));
            if (head.attackSpeed() > 0.0F) {
                lines.add(stat("attack_speed", head.attackSpeed(), ATTACK_COLOR));
            }
            return List.copyOf(lines);
        }).orElseGet(List::of);
    }

    /** One plating piece's stats, in the same order and with the same x10 as an assembled piece's. */
    public static List<Component> platingStats(Material.PlatingPiece piece) {
        return List.of(
                stat("durability", piece.durability(), DURABILITY_COLOR),
                stat("armor", piece.armor(), ARMOR_COLOR),
                stat("toughness", piece.toughness(), ARMOR_COLOR),
                stat("knockback_resistance", piece.knockbackResistance() * 10, ARMOR_COLOR));
    }

    /** What a handle part of this material contributes: a durability multiplier plus a flat bonus. */
    public static List<Component> handleStats(Material material) {
        return material.handle().<List<Component>>map(handle -> List.of(
                stat("handle_modifier", handle.durabilityModifier(), MODIFIER_COLOR),
                stat("handle_durability", handle.durability(), DURABILITY_COLOR)))
                .orElseGet(List::of);
    }

    /** What a binding (upstream's "extra") part of this material contributes: flat durability. */
    public static List<Component> extraStats(Material material) {
        return material.extraDurability().<List<Component>>map(extra -> List.of(
                stat("extra_durability", extra, DURABILITY_COLOR)))
                .orElseGet(List::of);
    }

    /**
     * What a bow limb of this material contributes (issue #392, upstream {@code
     * BowMaterialStats#getLocalizedInfo}). The draw speed is shown as {@code 1/drawspeed} -- upstream
     * stores "how fast", displays "how long" -- which is why steel's 0.4 reads as 2.5 while paper's
     * 1.5 reads as 0.67.
     */
    public static List<Component> bowStats(Material material) {
        return material.bow().<List<Component>>map(bow -> List.of(
                stat("drawspeed", 1.0F / bow.drawspeed(), DRAWSPEED_COLOR),
                stat("range", bow.range(), RANGE_COLOR),
                stat("bonus_damage", bow.bonusDamage(), BOW_DAMAGE_COLOR)))
                .orElseGet(List::of);
    }

    /** What a bow string of this material contributes: one multiplier (upstream {@code BowStringMaterialStats}). */
    public static List<Component> bowstringStats(Material material) {
        return material.bowstring().<List<Component>>map(bowstring -> List.of(
                stat("bowstring_modifier", bowstring.modifier(), MODIFIER_COLOR)))
                .orElseGet(List::of);
    }

    /**
     * What an arrow shaft of this material contributes (issue #626, upstream
     * {@code ArrowShaftMaterialStats#getLocalizedInfo}): the ammo multiplier, then the flat bonus
     * ammo. The bonus takes {@code COLOR_Ammo = HeadMaterialStats.COLOR_Durability} upstream, which
     * is the same green {@link #DURABILITY_COLOR} is.
     */
    public static List<Component> shaftStats(Material material) {
        return material.shaft().<List<Component>>map(shaft -> List.of(
                stat("shaft_modifier", shaft.modifier(), MODIFIER_COLOR),
                stat("bonus_ammo", shaft.bonusAmmo(), DURABILITY_COLOR)))
                .orElseGet(List::of);
    }

    /**
     * What a fletching of this material contributes (issue #626, upstream
     * {@code FletchingMaterialStats#getLocalizedInfo}): the ammo multiplier first, then the
     * accuracy as a whole percent ({@code formatNumberPercent} -- leaf's 0.5 reads 50%).
     */
    public static List<Component> fletchingStats(Material material) {
        return material.fletching().<List<Component>>map(fletching -> List.of(
                stat("fletching_modifier", fletching.modifier(), MODIFIER_COLOR),
                percentStat("accuracy", fletching.accuracy(), ACCURACY_COLOR)))
                .orElseGet(List::of);
    }

    /**
     * One line per trait: its name in {@code color}, its description as hover text.
     *
     * <p>Issue #376 (maintainer decision, 2026-08-14) collapsed this from three lines per trait
     * (name, grey description, spacer) to one, which is what upstream's {@code GuiPartBuilder} and
     * {@code GuiToolStation} both show -- a name in the material's colour with
     * {@code getLocalizedDesc()} handed to the panel as that row's tooltip. It roughly thirds the
     * scroll length of a many-trait material, which is the point.
     */
    public static List<Component> traits(@Nullable TextColor color, List<ResourceLocation> traitIds) {
        return traitIds.stream().map(id -> traitLine(color, id, ItemStack.EMPTY)).toList();
    }

    /**
     * An assembled tool's traits, each in the colour of the material that gives it
     * ({@link ToolAssemblyRecipes#traitGiver}), so a tool's tooltip and the Tool Station's trait
     * panel never disagree about which material a trait came from.
     *
     * <p>Takes the stack since parity audit T26 (issue #457): a trait's extra-info line rides its
     * row's hover, and three of the eight upstream ports read live stack state (jagged and stonebound
     * their wear, alien its distributed pool). {@link #traits}, whose caller is the Part Builder and
     * has no assembled tool at all, keeps showing the constant-valued ones only.
     */
    public static List<Component> toolTraits(@Nullable HolderLookup.Provider registries, List<ResourceLocation> traitIds,
            ItemStack tool) {
        return traitIds.stream().map(id -> traitLine(traitColor(registries, tool, id), id, tool)).toList();
    }

    /** The colour of the material giving {@code tool} this trait, or {@code null} when nothing accounts for it. */
    @Nullable
    private static TextColor traitColor(@Nullable HolderLookup.Provider registries, ItemStack tool, ResourceLocation id) {
        return registries == null ? null : ToolAssemblyRecipes.traitGiver(registries, tool, id)
                .flatMap(giver -> MaterialDisplay.lookup(registries, giver)).map(Material::color).orElse(null);
    }

    /**
     * The trait ids stored on an assembled tool, or an empty list for anything else -- run through
     * {@link ForgeweaveTraits#canonical(List)} since #1103, so a tool built before a merge shows
     * the family that replaced its old names rather than a raw lang key, and shows it once.
     */
    public static List<ResourceLocation> traitIdsOf(ItemStack stack) {
        List<ResourceLocation> ids = stack.get(ForgeweaveDataComponents.TRAITS.get());
        return ids == null ? List.of() : ForgeweaveTraits.canonical(ids);
    }

    /**
     * One {@code Label: value} line with only the value coloured, as upstream's {@code formatNumber},
     * explaining itself on hover from {@code gui.forgeweave.stat.<key>.desc} (issue #376, ported from
     * upstream's {@code stat.<type>.<stat>.desc} entries -- {@code IMaterialStats#getLocalizedDesc},
     * which every panel that shows a stat row hands to the panel as that row's tooltip).
     */
    public static Component stat(String key, float value, TextColor color) {
        return withHover(Component.translatable("gui.forgeweave.stat." + key,
                Component.literal(formatNumber(value)).withStyle(Style.EMPTY.withColor(color))),
                Component.translatable("gui.forgeweave.stat." + key + ".desc"));
    }

    /** {@link #stat} with the value as a whole percent -- upstream's {@code formatNumberPercent}. */
    public static Component percentStat(String key, float fraction, TextColor color) {
        return withHover(Component.translatable("gui.forgeweave.stat." + key,
                Component.literal(formatPercent(fraction)).withStyle(Style.EMPTY.withColor(color))),
                Component.translatable("gui.forgeweave.stat." + key + ".desc"));
    }

    /**
     * Upstream {@code TooltipBuilder#addAmmo}, the line {@code ProjectileCore#getInformation} leads
     * with instead of durability (issue #697): {@code Ammo: x/y} in the durability colours, with
     * {@code x = floor(remaining / ratio)} and {@code y = floor(max / ratio)} -- an emerald's
     * percentage durability bonus simply floors. {@code Ammo: Empty} while Broken
     * ({@code textIfEmpty}). Shared by the item tooltip and the station panel.
     */
    public static Component ammoStat(ItemStack tool) {
        if (dev.gkissel.forgeweave.item.ToolItem.isBroken(tool)) {
            return Component.translatable("tooltip.forgeweave.ammo.empty")
                    .withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD);
        }
        int current = AmmoToolItem.currentAmmo(tool);
        int max = AmmoToolItem.maxAmmo(tool);
        float ratio = max > 0 ? (float) current / max : 0.0F;
        return Component.translatable("tooltip.forgeweave.ammo",
                Component.literal(Integer.toString(current)).withStyle(Style.EMPTY.withColor(durabilityColor(ratio))),
                Component.literal(Integer.toString(max)).withStyle(Style.EMPTY.withColor(DURABILITY_COLOR)));
    }

    /** {@code Durability: 120/160}, the remaining half on upstream's wear ramp and the max on green. */
    public static Component durabilityStat(int remaining, int max) {
        float ratio = max > 0 ? (float) remaining / max : 0.0F;
        Component value = Component.literal(formatNumber(remaining))
                .withStyle(Style.EMPTY.withColor(durabilityColor(ratio)))
                .append(Component.literal("/").withStyle(ChatFormatting.GRAY))
                .append(Component.literal(formatNumber(max)).withStyle(Style.EMPTY.withColor(DURABILITY_COLOR)));
        return withHover(Component.translatable("gui.forgeweave.stat.durability", value),
                Component.translatable("gui.forgeweave.stat.durability.desc"));
    }

    /**
     * Upstream's {@code CustomFontColor#valueToColorCode}: a red-through-green ramp over the first
     * third of the hue wheel, clamped so a nearly-dead tool still reads as red rather than wrapping.
     */
    public static TextColor durabilityColor(float ratio) {
        float hue = Mth.clamp(ratio / 3.0F, 0.01F, 0.5F);
        return TextColor.fromRgb(Color.HSBtoRGB(hue, 0.65F, 0.8F) & 0xFFFFFF);
    }

    public static String formatNumber(float value) {
        return FORMAT.format(value);
    }

    /**
     * A fraction as whole percent, upstream's {@code Util.dfPercent} -- the wording every
     * extra-info line that reports a chance or a bonus fraction uses ({@code
     * ForgeweaveModifiers#extraInfo}, {@code ForgeweaveTraits#extraInfo}). Public for the same
     * reason {@link #formatNumber} is: one formatter for the whole mod, as upstream has exactly one.
     */
    public static String formatPercent(float fraction) {
        return PERCENT.format(fraction);
    }

    /**
     * The Part Builder's centred readout, upstream's {@code gui.partbuilder.material_value} =
     * {@code "Material Value: %s %s"} ({@code GuiPartBuilder:116-138}, issue #378). Two things had
     * been missing: the amount is normalised to <b>ingots</b> and may be fractional
     * ({@code matchAmount / (float) Material.VALUE_Ingot} through {@code Util.df}, which is
     * {@link #formatNumber}) where this used to print the raw shard-unit count, and the material's
     * own name follows it -- with two material slots (issue #306) that name is the only thing saying
     * which of the two stacks the total was counted against.
     *
     * <p>Only the <em>amount</em> goes {@code DARK_RED} when it falls short of the pattern's cost;
     * upstream wraps just that substring and lets the label stay in the line's own grey.
     */
    public static Component materialValue(float ingots, boolean enough, ResourceLocation materialId) {
        Component amount = Component.literal(formatNumber(ingots));
        return Component.translatable("gui.forgeweave.part_builder.material_value",
                enough ? amount : amount.copy().withStyle(ChatFormatting.DARK_RED),
                MaterialDisplay.plainName(materialId));
    }

    private static Component traitLine(@Nullable TextColor color, ResourceLocation id, ItemStack tool) {
        // #1103: the name and the description come off the family's own keys where this id is a rung
        // of one, with the roman numeral appended and the rung's numbers interpolated.
        id = ForgeweaveTraits.canonical(id);
        MutableComponent name = TraitFamilies.name(id);
        MutableComponent description = TraitFamilies.description(id);
        if (!tool.isEmpty()) {
            // Upstream's getExtraInfo is only ever reached through an assembled tool's modifier list
            // (TooltipBuilder#addModifierInfo), so the Part Builder's material rows show none of it.
            for (Component extra : ForgeweaveTraits.extraInfo(id, tool)) {
                description.append("\n").append(extra);
            }
        }
        return withHover(
                color == null ? name.withStyle(ChatFormatting.WHITE) : name.withStyle(Style.EMPTY.withColor(color)),
                description);
    }

    /**
     * A panel row that explains itself on hover (issue #258 for modifier rows, generalised to stat
     * and trait rows by #376): the row itself as a heading over {@code description} in grey, carried
     * as a {@code SHOW_TEXT} event on the row's own style so the screen's hit-testing needs no
     * parallel tooltip list -- which is upstream's shape, a {@code tips} list indexed in lockstep
     * with the text list. A {@code HoverEvent} is chat-common, so this class stays client-free.
     */
    private static Component withHover(MutableComponent line, Component description) {
        Component hover = line.copy().append("\n").append(description.copy().withStyle(ChatFormatting.GRAY));
        return line.withStyle(style -> style.withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, hover)));
    }

    private StationText() {}
}
