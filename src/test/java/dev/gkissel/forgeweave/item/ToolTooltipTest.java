package dev.gkissel.forgeweave.item;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Color;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import com.mojang.serialization.Lifecycle;

import net.minecraft.ChatFormatting;
import net.minecraft.SharedConstants;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.RegistrationInfo;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.block.Block;

import dev.gkissel.forgeweave.api.modifier.Modifier;
import dev.gkissel.forgeweave.client.StationText;
import dev.gkissel.forgeweave.config.ForgeweaveConfig;
import dev.gkissel.forgeweave.material.Material;
import dev.gkissel.forgeweave.material.ShippedMaterials;
import dev.gkissel.forgeweave.menu.ToolAssemblyRecipes;
import dev.gkissel.forgeweave.modifier.ModifierApplication;
import dev.gkissel.forgeweave.modifier.Embossing;
import dev.gkissel.forgeweave.modifier.ModifierEntry;
import dev.gkissel.forgeweave.tool.ArmorStats;
import dev.gkissel.forgeweave.tool.LauncherStats;
import dev.gkissel.forgeweave.tool.ToolLevel;
import dev.gkissel.forgeweave.tool.ToolLeveling;
import dev.gkissel.forgeweave.tool.ToolConstants;
import dev.gkissel.forgeweave.tool.ToolMaterials;
import dev.gkissel.forgeweave.tool.ToolStats;
import javax.annotation.Nullable;

import dev.gkissel.forgeweave.trait.TraitFamilies;
import dev.gkissel.forgeweave.trait.WarMemory;

/**
 * Pins {@link ToolTooltip#append}'s compact-vs-Shift line assembly (issue #54; structure ported
 * from upstream 1.12, see {@link ToolTooltip}'s javadoc and NOTICE.md). Materials/stats mirror the
 * shipped stone-head/wood-binding/wood-handle pickaxe {@code ToolStationGameTests} builds
 * (durability 160, mining speed 4.0, attack damage 3.0).
 */
class ToolTooltipTest {

    private static final ResourceLocation STONE_ID = ResourceLocation.fromNamespaceAndPath("forgeweave", "stone");
    private static final ResourceLocation WOOD_ID = ResourceLocation.fromNamespaceAndPath("forgeweave", "wood");
    private static final ResourceLocation CHEAP_TRAIT = ResourceLocation.fromNamespaceAndPath("forgeweave", "cheap");
    // Issue #493: stone's head part grants cheapskate, not the general cheap -- see stone().
    private static final ResourceLocation CHEAPSKATE_TRAIT =
            ResourceLocation.fromNamespaceAndPath("forgeweave", "cheapskate");
    private static final ResourceLocation LIGHTWEIGHT_TRAIT =
            ResourceLocation.fromNamespaceAndPath("forgeweave", "lightweight");
    private static final ResourceLocation HASTE_ID = ResourceLocation.fromNamespaceAndPath("forgeweave", "haste");
    private static final ResourceLocation ECOLOGICAL_TRAIT =
            ResourceLocation.fromNamespaceAndPath("forgeweave", "ecological");
    private static final ResourceLocation BLOODTALLY_TRAIT =
            ResourceLocation.fromNamespaceAndPath("forgeweave", "bloodtally");
    private static final ResourceLocation WARMEMORY_TRAIT =
            ResourceLocation.fromNamespaceAndPath("forgeweave", "warmemory");

    private static final ToolStats.Stats PICKAXE_STATS = new ToolStats.Stats(160, 4.0F, 3.0F);
    private static final TextColor STONE_COLOR = TextColor.fromRgb(0x999999);
    private static final TextColor WOOD_COLOR = TextColor.fromRgb(0x8E661B);
    private static final TextColor ATTACK_COLOR = TextColor.fromRgb(0xD76464);
    private static final TextColor SPEED_COLOR = TextColor.fromRgb(0x78A0CD);
    private static final TextColor MODIFIER_COLOR = TextColor.fromRgb(0xB9B95A);
    /** Upstream {@code ModHaste}'s own colour (parity audit T26, issue #457). */
    private static final TextColor HASTE_COLOR = TextColor.fromRgb(0x910000);
    private static final TextColor DRAWSPEED_COLOR = TextColor.fromRgb(0x808080);
    private static final TextColor RANGE_COLOR = TextColor.fromRgb(0x8CAFAF);
    private static final TextColor BOW_DAMAGE_COLOR = TextColor.fromRgb(0x9B5041);

    @BeforeAll
    static void bootstrapMinecraft() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void appendDoesNothingForAnUnassembledStack() {
        ItemStack stack = new ItemStack(ForgeweaveItems.TOOL_PICKAXE.get());

        List<Component> tooltip = new ArrayList<>();
        ToolTooltip.append(stack, null, true, 3.0F, tooltip);

        assertEquals(List.of(), tooltip);
    }

    @Test
    void compactTooltipShowsDurabilityAttackDamageAndFreeModifierSlots() {
        ItemStack stack = assembledPickaxe(40, List.of());

        List<Component> tooltip = new ArrayList<>();
        ToolTooltip.append(stack, null, false, 3.0F, tooltip);

        assertEquals(List.of(durabilityLine(120, 160), attackLine(3.0F), pierceLine(), slotsLine(3)), tooltip);
    }

    /**
     * Issue #303: the warmace's innate is vanilla's own mace ({@code WarmaceItem}), never a {@code
     * ForgeweaveInnates.Innate} seam, so without {@code innateId}'s carve-out it showed no line at all
     * -- unlike every other weapon. Same shape as the pickaxe's pierce line above.
     */
    @Test
    void compactTooltipShowsTheWarmaceSmashInnateLine() {
        ItemStack stack = assembledWarmace(40, List.of());

        List<Component> tooltip = new ArrayList<>();
        ToolTooltip.append(stack, null, false, 7.0F, tooltip);

        assertEquals(List.of(durabilityLine(120, 160), attackLine(7.0F), smashLine(), slotsLine(3)), tooltip);
    }

    /**
     * Issue #105 (retuned by #344): an applied Modifier shows its name and level, and the free-slot
     * count drops by one per <em>level</em> it occupies. Haste's level is in redstone, so 51 of them
     * read as level 2 with the current level 51/100 full -- upstream's
     * {@code ModifierNBT.IntegerNBT#extraInfo} -- and two levels leave one of the three slots free.
     */
    @Test
    void compactTooltipListsModifiersWithTheirLevelAndProgress() {
        ItemStack stack = assembledPickaxe(40, List.of());
        stack.set(ForgeweaveDataComponents.MODIFIERS.get(),
                List.of(new ModifierEntry(ResourceLocation.fromNamespaceAndPath("forgeweave", "haste"), 51)));

        List<Component> tooltip = new ArrayList<>();
        ToolTooltip.append(stack, null, false, 3.0F, tooltip);

        assertEquals(List.of(
                durabilityLine(120, 160),
                attackLine(3.0F),
                pierceLine(),
                // Parity audit T26 (#457): haste II is upstream's own "Haster", in haste's own colour.
                Component.translatable("modifier.forgeweave.haste.name2")
                        .withStyle(Style.EMPTY.withColor(HASTE_COLOR))
                        .append(Component.literal(" (51/100)").withStyle(ChatFormatting.GRAY)),
                slotsLine(1)),
                tooltip);
    }

    /**
     * Issue #1102: the compact tier keeps showing only the modifier's name and level -- the same tier
     * split a trait's own line already has (a trait's description is Shift-only, in {@link
     * #appendPartSections}). Haste's own description is unaffected by this issue, only whether it is
     * shown at all in this tier.
     */
    @Test
    void compactTooltipModifierLineHasNoDescription() {
        ItemStack stack = assembledPickaxe(40, List.of());
        stack.set(ForgeweaveDataComponents.MODIFIERS.get(),
                List.of(new ModifierEntry(HASTE_ID, 51)));

        List<Component> tooltip = new ArrayList<>();
        ToolTooltip.append(stack, null, false, 3.0F, tooltip);

        assertTrue(tooltip.stream().noneMatch(line -> line.toString().contains("modifier.forgeweave.haste.description")),
                () -> "compact tier should show no modifier description, got " + tooltip);
    }

    /**
     * Issue #1102: Shift's detailed tier appends the modifier's own description, in the same
     * name-colon-description shape a trait's line already has ({@link #traitLine}) -- fixing "a player
     * hovering a tool can read what every trait does and nothing about any modifier."
     */
    @Test
    void detailedTooltipAppendsTheModifierDescriptionToItsLine() {
        ItemStack stack = assembledPickaxe(40, List.of());
        stack.set(ForgeweaveDataComponents.MODIFIERS.get(), List.of(new ModifierEntry(HASTE_ID, 51)));

        List<Component> tooltip = new ArrayList<>();
        ToolTooltip.append(stack, null, true, 3.0F, tooltip);

        Component expected = Component.translatable("modifier.forgeweave.haste.name2")
                .withStyle(Style.EMPTY.withColor(HASTE_COLOR))
                .append(Component.literal(" (51/100)").withStyle(ChatFormatting.GRAY))
                .append(Component.literal(": ").withStyle(ChatFormatting.GRAY))
                .append(ModifierApplication.description(HASTE_ID).copy().withStyle(ChatFormatting.GRAY));
        assertTrue(tooltip.contains(expected), () -> "expected " + expected + " in " + tooltip);
    }

    /**
     * Issue #955: bloodtally's live state is exactly one line, so the compact tier shows it too, even
     * with no Shift and no registries -- it's read straight off {@code ForgeweaveDataComponents#TRAITS}
     * and {@code #KILL_TALLY}, neither of which needs a Material lookup.
     */
    @Test
    void compactTooltipShowsABloodtallyStateLineWhenItFitsOnOneLine() {
        ItemStack stack = assembledPickaxe(40, List.of(BLOODTALLY_TRAIT));
        stack.set(ForgeweaveDataComponents.KILL_TALLY.get(), 37);

        List<Component> tooltip = new ArrayList<>();
        ToolTooltip.append(stack, null, false, 3.0F, tooltip);

        assertEquals(List.of(durabilityLine(120, 160), attackLine(3.0F), pierceLine(), slotsLine(3),
                        bloodtallyStateLine("1.11", 37, "6")),
                tooltip);
    }

    /** ... and a tool with no kills yet shows no extra line, since bloodtally's own state is empty. */
    @Test
    void compactTooltipShowsNoBloodtallyLineWithAnEmptyTally() {
        ItemStack stack = assembledPickaxe(40, List.of(BLOODTALLY_TRAIT));

        List<Component> tooltip = new ArrayList<>();
        ToolTooltip.append(stack, null, false, 3.0F, tooltip);

        assertEquals(List.of(durabilityLine(120, 160), attackLine(3.0F), pierceLine(), slotsLine(3)), tooltip);
    }

    /**
     * Issue #955: warmemory's state comes to more than one line (its per-type entries plus the cap
     * line), so unlike bloodtally it never shows in the compact tier, only Shift's.
     */
    @Test
    void compactTooltipOmitsWarmemorySinceItsStateIsMoreThanOneLine() {
        ItemStack stack = assembledPickaxe(40, List.of(WARMEMORY_TRAIT));
        stack.set(ForgeweaveDataComponents.WAR_MEMORY.get(),
                WarMemory.EMPTY.with(ResourceLocation.withDefaultNamespace("zombie"), 12));

        List<Component> tooltip = new ArrayList<>();
        ToolTooltip.append(stack, null, false, 3.0F, tooltip);

        assertEquals(List.of(durabilityLine(120, 160), attackLine(3.0F), pierceLine(), slotsLine(3)), tooltip);
    }

    /**
     * Issue #955: in the detailed (Shift) tier, a trait's state line sits directly under its own name
     * line inside its part section -- here bloodtally granted generally by a wood part, so it shows
     * once per wood-part section (binding and handle).
     */
    @Test
    void detailedTooltipShowsATraitsStateLineDirectlyUnderItsNameLine() {
        ItemStack stack = assembledPickaxe(40, List.of());
        stack.set(ForgeweaveDataComponents.KILL_TALLY.get(), 37);

        MappedRegistry<Material> registry = new MappedRegistry<>(Material.REGISTRY, Lifecycle.stable());
        registry.register(ResourceKey.create(Material.REGISTRY, STONE_ID), stone(), RegistrationInfo.BUILT_IN);
        registry.register(ResourceKey.create(Material.REGISTRY, WOOD_ID), woodWithBloodtally(), RegistrationInfo.BUILT_IN);
        HolderLookup.Provider registries = HolderLookup.Provider.create(Stream.of(registry.asLookup()));

        List<Component> tooltip = new ArrayList<>();
        ToolTooltip.append(stack, registries, true, 3.0F, tooltip);

        int traitIndex = tooltip.indexOf(traitLine("bloodtally", WOOD_COLOR));
        assertTrue(traitIndex >= 0, "bloodtally's own name line should be present: " + tooltip);
        assertEquals(bloodtallyStateLine("1.11", 37, "6"), tooltip.get(traitIndex + 1));
    }

    private static Component bloodtallyStateLine(String bonus, int kills, String cap) {
        return Component.translatable("tooltip.forgeweave.trait.bloodtally", bonus, kills, cap)
                .withStyle(ChatFormatting.GRAY);
    }

    /** {@link #wood()} with bloodtally in place of ecological -- issue #955's detailed-tier fixture. */
    private static Material woodWithBloodtally() {
        return new Material(
                new Material.Head(35, 2.0F, 2.0F),
                new Material.Handle(1.0F, 25),
                15,
                incorrectForTool("wooden"),
                Material.Traits.general(BLOODTALLY_TRAIT),
                List.of(),
                Ingredient.of(Items.STICK),
                WOOD_COLOR);
    }

    /**
     * Issue #922 (docs/SCOPE.md M7, D-M7-8): the level name and XP lines sit right after the
     * durability block, upstream's own placement, and are omitted entirely from a tool that has
     * never earned or banked XP -- {@code ForgeweaveConfig.enabled} answers "on" with no loaded
     * {@code SERVER} spec (its own javadoc), so this exercises the flag-on path by construction.
     */
    @Test
    void compactTooltipShowsTheLevelNameAndXpRightAfterDurability() {
        ItemStack stack = assembledPickaxe(40, List.of());
        stack.set(ForgeweaveDataComponents.TOOL_LEVEL.get(), new ToolLevel(2, 30, 2));

        List<Component> tooltip = new ArrayList<>();
        ToolTooltip.append(stack, null, false, 3.0F, tooltip);

        int needed = ToolLeveling.xpForLevelup(2, ForgeweaveConfig.DEFAULT_BASE_XP_DEFAULT, ForgeweaveConfig.LEVEL_MULTIPLIER_FLOOR);
        assertEquals(List.of(
                durabilityLine(120, 160),
                levelNameLine(2),
                xpLine(30, needed),
                attackLine(3.0F),
                pierceLine(),
                slotsLine(5)), // #921: the two level bonus slots count in freeSlots()
                tooltip);
    }

    /**
     * Armor shows what a tool shows after its own stat block: level and XP, its Modifiers and free
     * slots, and on Shift one section per part. Before this a piece listed only its armor stats.
     */
    @Test
    void armorTooltipShowsLevelModifiersAndPartSections() {
        ResourceLocation elytraFlight = ResourceLocation.fromNamespaceAndPath("forgeweave", "elytra_flight");
        ItemStack piece = new ItemStack(ForgeweaveItems.ARMOR_CHESTPLATE.get());
        piece.set(ForgeweaveDataComponents.TOOL_MATERIALS.get(),
                new ToolMaterials(STONE_ID, Optional.of(WOOD_ID), Optional.empty(), List.of(STONE_ID, WOOD_ID)));
        piece.set(ForgeweaveDataComponents.ARMOR_STATS.get(), new ArmorStats(6, 0, 0, 200));
        piece.set(DataComponents.MAX_DAMAGE, 200);
        piece.set(ForgeweaveDataComponents.TOOL_LEVEL.get(), new ToolLevel(2, 30, 2));
        piece.set(ForgeweaveDataComponents.MODIFIERS.get(), List.of(new ModifierEntry(elytraFlight, 1)));

        List<Component> compact = new ArrayList<>();
        ToolTooltip.appendArmor(piece, registriesWithStoneAndWood(), false, compact);
        assertTrue(compact.contains(levelNameLine(2)), () -> "no level line in " + compact);
        assertTrue(compact.stream().anyMatch(line -> line.toString().contains("modifier.forgeweave.elytra_flight")),
                () -> "no modifier line in " + compact);
        assertTrue(compact.stream().anyMatch(line -> line.toString().contains("tooltip.forgeweave.modifier_slots")),
                () -> "no free slot line in " + compact);
        assertTrue(compact.stream().noneMatch(line -> line.toString().contains("tooltip.forgeweave.part_name")),
                () -> "part sections are Shift-only, got " + compact);

        List<Component> detailed = new ArrayList<>();
        ToolTooltip.appendArmor(piece, registriesWithStoneAndWood(), true, detailed);
        assertEquals(2, detailed.stream().filter(line -> line.toString().contains("tooltip.forgeweave.part_name")).count(),
                () -> "one section per part (plating, maille), got " + detailed);
    }

    /** A tool that never earned or banked any XP shows neither line -- no {@code tool_level} component at all. */
    @Test
    void compactTooltipHidesLevelAndXpWhenTheComponentIsAbsent() {
        ItemStack stack = assembledPickaxe(40, List.of());

        List<Component> tooltip = new ArrayList<>();
        ToolTooltip.append(stack, null, false, 3.0F, tooltip);

        assertEquals(List.of(durabilityLine(120, 160), attackLine(3.0F), pierceLine(), slotsLine(3)), tooltip);
    }

    /**
     * {@code toolLeveling} off silences both lines even on a stack that already banked XP -- same
     * test seam {@link ToolLeveling#addXp(ItemStack, int, net.minecraft.server.level.ServerPlayer,
     * boolean)} uses for its own off path, since a {@code SERVER} spec never loads in a unit test.
     */
    @Test
    void levelAndXpAreHiddenWhenLevelingIsOff() {
        ItemStack stack = assembledPickaxe(40, List.of());
        stack.set(ForgeweaveDataComponents.TOOL_LEVEL.get(), new ToolLevel(2, 30, 2));

        List<Component> tooltip = new ArrayList<>();
        ToolTooltip.appendLevel(stack, false, tooltip);

        assertEquals(List.of(), tooltip);
    }

    /**
     * Issue #379: a broken tool keeps the {@code Durability: } label and only swaps the numbers for
     * the bold dark-red word, which is upstream's {@code TooltipBuilder#addDurability(true)}.
     */
    @Test
    void brokenToolKeepsTheDurabilityLabelWithBrokenAsItsValue() {
        ItemStack stack = assembledPickaxe(159, List.of());
        stack.set(ForgeweaveDataComponents.BROKEN.get(), true);

        List<Component> tooltip = new ArrayList<>();
        ToolTooltip.append(stack, null, false, 0.0F, tooltip);

        assertEquals(List.of(
                Component.translatable("tooltip.forgeweave.durability").append(": ")
                        .append(Component.translatable("tooltip.forgeweave.broken")
                                .withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD)),
                attackLine(0.0F),
                pierceLine(),
                slotsLine(3)),
                tooltip);
    }

    /**
     * Issue #379: the compact tier closes with upstream's {@code tooltip.tool.holdShift} hint, and
     * the decision is a parameter so both answers are reachable without a loaded CLIENT config (the
     * gate itself is {@link ToolTooltip#shiftHint}, see {@code ForgeweaveClientConfig}'s javadoc).
     */
    @Test
    void shiftHintAppendsABlankLineAndTheHintWhenShown() {
        List<Component> tooltip = new ArrayList<>();
        ToolTooltip.appendShiftHint(true, tooltip);

        assertEquals(List.of(
                Component.empty(),
                Component.translatable("tooltip.forgeweave.hold_shift_stats").withStyle(ChatFormatting.GRAY)),
                tooltip);
    }

    @Test
    void shiftHintAddsNothingWhenNotShown() {
        List<Component> tooltip = new ArrayList<>();
        ToolTooltip.appendShiftHint(false, tooltip);

        assertEquals(List.of(), tooltip);
    }

    /**
     * The hint is gated on a {@code CLIENT} config that a unit test (like a dedicated server) never
     * loads, so {@link ToolTooltip#shiftHint} must answer false rather than throw -- otherwise every
     * {@code appendHoverText} call below would crash instead of returning a tooltip.
     */
    @Test
    void shiftHintIsSilentlyOffWhileTheClientConfigIsUnloaded() {
        assertEquals(false, ToolTooltip.shiftHint(TooltipFlag.NORMAL));
    }

    /**
     * Issue #380: the Shift tier's part block is one section per slot -- underlined part name in the
     * slot material's color, that part's stat block, that part's traits in the same color -- in the
     * tool's own slot order, with a blank line before each. The pickaxe's stone head shows the head
     * block (including its tier line) and stone's trait; its two wood parts show the extra and
     * handle blocks and wood's trait, each attributed to its own slot rather than pooled.
     */
    @Test
    void detailedTooltipShowsOneSectionPerPartSlot() {
        ItemStack stack = assembledPickaxe(40, List.of(CHEAPSKATE_TRAIT, ECOLOGICAL_TRAIT));
        HolderLookup.Provider registries = registriesWithStoneAndWood();

        List<Component> tooltip = new ArrayList<>();
        ToolTooltip.append(stack, registries, true, 3.0F, tooltip);

        assertEquals(List.of(
                durabilityLine(120, 160),
                attackLine(3.0F),
                pierceLine(),
                slotsLine(3),
                statLine("tooltip.forgeweave.mining_speed", "4", SPEED_COLOR),
                tierLine("stone"),
                Component.empty(),
                partName("stone", STONE_COLOR, "pickaxe_head"),
                guiStat("durability", "120", durabilityColor(1.0F)),
                guiStat("mining_speed", "4", SPEED_COLOR),
                guiStat("attack_damage", "3", ATTACK_COLOR),
                tierLine("stone"),
                traitLine("cheapskate", STONE_COLOR),
                Component.empty(),
                partName("wood", WOOD_COLOR, "tool_binding"),
                guiStat("extra_durability", "15", durabilityColor(1.0F)),
                traitLine("ecological", WOOD_COLOR),
                Component.empty(),
                partName("wood", WOOD_COLOR, "tool_handle"),
                guiStat("handle_modifier", "1", MODIFIER_COLOR),
                guiStat("handle_durability", "25", durabilityColor(1.0F)),
                traitLine("ecological", WOOD_COLOR)),
                tooltip);
    }

    /**
     * Issue #380: a multi-head tool gets a section per slot, positionally. The hammer's slots are
     * tough tool rod, hammer head, large plate, large plate ({@code ToolConstants#HAMMER}), so a
     * build whose two large plates differ shows two large-plate sections in different colors -- the
     * attribution the old flat list could not express at all.
     */
    @Test
    void detailedTooltipSectionsAreOneMultiHeadSlotEach() {
        ItemStack stack = assembledTool(ForgeweaveItems.TOOL_HAMMER.get(), 40, List.of(CHEAPSKATE_TRAIT, ECOLOGICAL_TRAIT),
                new ToolMaterials(STONE_ID, Optional.empty(), Optional.of(WOOD_ID),
                        List.of(WOOD_ID, STONE_ID, STONE_ID, WOOD_ID)));

        List<Component> tooltip = new ArrayList<>();
        ToolTooltip.append(stack, registriesWithStoneAndWood(), true, 7.0F, tooltip);

        assertEquals(List.of(
                partName("wood", WOOD_COLOR, "tough_tool_rod"),
                partName("stone", STONE_COLOR, "hammer_head"),
                partName("stone", STONE_COLOR, "large_plate"),
                partName("wood", WOOD_COLOR, "large_plate")),
                tooltip.stream().filter(line -> line.getStyle().isUnderlined()).toList());
        // The last slot's traits are wood's, not the head materials' -- per-part attribution.
        assertEquals(traitLine("ecological", WOOD_COLOR), tooltip.get(tooltip.size() - 1));
    }

    /** The large plate is a head part, but a longbow's grip adds only binding durability. */
    @Test
    void aLongbowsLargePlateShowsOnlyItsBindingDurability() {
        ItemStack stack = assembledTool(ForgeweaveItems.TOOL_LONGBOW.get(), 40, List.of(),
                new ToolMaterials(WOOD_ID, Optional.of(STONE_ID), Optional.empty(), List.of(WOOD_ID, WOOD_ID, STONE_ID, WOOD_ID)));

        List<Component> tooltip = new ArrayList<>();
        ToolTooltip.append(stack, registriesWithStoneAndWood(), true, 3.0F, tooltip);

        assertEquals(List.of(guiStat("extra_durability", "20", durabilityColor(1.0F)), traitLine("cheap", STONE_COLOR)),
                section(tooltip, partName("stone", STONE_COLOR, "large_plate")));
    }

    /** Each armor part shows the numbers its own material has for it (issue #1481). */
    @Test
    void everyArmorPartShowsItsOwnNumbers() {
        ItemStack piece = new ItemStack(ForgeweaveItems.ARMOR_HEAVY_CHESTPLATE.get());
        piece.set(ForgeweaveDataComponents.TOOL_MATERIALS.get(), new ToolMaterials(WOOD_ID, Optional.of(STONE_ID),
                Optional.empty(), List.of(WOOD_ID, WOOD_ID, STONE_ID)));
        piece.set(ForgeweaveDataComponents.ARMOR_STATS.get(), new ArmorStats(6, 0, 0, 200));

        List<Component> tooltip = new ArrayList<>();
        ToolTooltip.appendArmor(piece, registriesWithStoneAndWood(), true, tooltip);

        List<Component> plate = new ArrayList<>(StationText.armorPartStats(ToolConstants.HEAVY_CHESTPLATE,
                ToolConstants.Role.EXTRA, stone()));
        assertEquals(1, plate.size(), "a large plate has one number");
        plate.add(traitLine("cheap", STONE_COLOR));
        assertEquals(plate, section(tooltip, partName("stone", STONE_COLOR, "large_plate")));
        assertEquals(StationText.armorPartStats(ToolConstants.HEAVY_CHESTPLATE, ToolConstants.Role.MAILLE, wood()),
                section(tooltip, partName("wood", WOOD_COLOR, "maille")).subList(0, 2));
    }

    /** A trait on two parts is explained once and marked on the second; one that needs a tool says so. */
    @Test
    void anArmorTooltipSaysWhichTraitsAddNothing() throws IOException {
        HolderLookup.Provider registries = ShippedMaterials.registries("flint");
        ToolAssemblyRecipes.Entry entry = ToolAssemblyRecipes.ENTRIES.stream()
                .filter(row -> row.constants() == ToolConstants.HEAVY_CHESTPLATE).findFirst().orElseThrow();
        for (String[] expected : new String[][] {{"cobalt", "repeated"}, {"flint", "idle_on_armor"}}) {
            ItemStack piece = ToolAssemblyRecipes.assemble(registries, entry, List.of(forgeweave("cobalt"),
                    forgeweave("iron"), forgeweave(expected[0]))).orElseThrow();
            List<Component> tooltip = new ArrayList<>();
            ToolTooltip.appendArmor(piece, registries, true, tooltip);
            for (String note : List.of("repeated", "idle_on_armor")) {
                assertEquals(note.equals(expected[1]) ? 1 : 0, tooltip.stream()
                        .filter(line -> line.toString().contains("'tooltip.forgeweave.trait." + note + "'")).count(),
                        expected[0] + " large plate: " + note);
            }
        }
    }

    private static ResourceLocation forgeweave(String path) {
        return ResourceLocation.fromNamespaceAndPath("forgeweave", path);
    }

    /** The lines under {@code heading}, up to the next blank one. */
    private static List<Component> section(List<Component> tooltip, Component heading) {
        assertTrue(tooltip.contains(heading), () -> "no " + heading.getString() + " section in " + tooltip);
        return tooltip.stream().skip(tooltip.indexOf(heading) + 1L).takeWhile(line -> !line.equals(Component.empty())).toList();
    }

    /**
     * A stone handle gives cheap and not cheapskate, which stone keeps for its heads, so a cheapskate
     * from another part has that part's colour. An embossed trait has its donor's.
     */
    @Test
    void stationPanelColorsATraitAsTheMaterialThatGivesIt() {
        ItemStack tool = assembledTool(ForgeweaveItems.TOOL_LONGSWORD.get(), 0, List.of(),
                new ToolMaterials(WOOD_ID, Optional.of(WOOD_ID), Optional.of(STONE_ID), List.of(STONE_ID, WOOD_ID, WOOD_ID)));
        MappedRegistry<Material> registry = new MappedRegistry<>(Material.REGISTRY, Lifecycle.stable());
        registry.register(ResourceKey.create(Material.REGISTRY, STONE_ID), stone(), RegistrationInfo.BUILT_IN);
        Material wood = wood();
        registry.register(ResourceKey.create(Material.REGISTRY, WOOD_ID), new Material(wood.head(), wood.handle(),
                wood.extraDurability(), wood.incorrectForTool(), Material.Traits.general(CHEAPSKATE_TRAIT),
                wood.craftingItems(), wood.repairItem(), WOOD_COLOR, wood.bow(), wood.bowstring()), RegistrationInfo.BUILT_IN);
        ResourceLocation donor = ResourceLocation.fromNamespaceAndPath("forgeweave", "donor");
        TextColor donorColor = TextColor.fromRgb(0x123456);
        registry.register(ResourceKey.create(Material.REGISTRY, donor), new Material(wood.head(), wood.handle(),
                wood.extraDurability(), wood.incorrectForTool(), Material.Traits.general(LIGHTWEIGHT_TRAIT),
                wood.craftingItems(), wood.repairItem(), donorColor, wood.bow(), wood.bowstring()), RegistrationInfo.BUILT_IN);
        tool.set(ForgeweaveDataComponents.MODIFIERS.get(), List.of(new ModifierEntry(Embossing.idFor(donor), 1)));

        List<TextColor> colors = StationText.toolTraits(HolderLookup.Provider.create(Stream.of(registry.asLookup())),
                        List.of(CHEAP_TRAIT, CHEAPSKATE_TRAIT, LIGHTWEIGHT_TRAIT), tool)
                .stream().map(line -> line.getStyle().getColor()).toList();

        assertEquals(List.of(STONE_COLOR, WOOD_COLOR, donorColor), colors);
    }

    /** Upstream ToolCore.java:328-330: fewer materials than parts is a stack no section can describe. */
    @Test
    void detailedTooltipSkipsSectionsWhenMaterialsAreShorterThanThePartList() {
        ItemStack stack = assembledTool(ForgeweaveItems.TOOL_HAMMER.get(), 40, List.of(),
                new ToolMaterials(STONE_ID, Optional.empty(), Optional.of(WOOD_ID), List.of(WOOD_ID, STONE_ID)));

        List<Component> tooltip = new ArrayList<>();
        ToolTooltip.append(stack, registriesWithStoneAndWood(), true, 7.0F, tooltip);

        assertEquals(List.of(), tooltip.stream().filter(line -> line.getStyle().isUnderlined()).toList());
    }

    @Test
    void detailedTooltipDegradesGracefullyWithoutRegistries() {
        ItemStack stack = assembledPickaxe(40, List.of(CHEAPSKATE_TRAIT));

        List<Component> tooltip = new ArrayList<>();
        ToolTooltip.append(stack, null, true, 3.0F, tooltip);

        // Without registries a section keeps its heading -- both halves of it are plain translatable
        // text (PartItem's pattern) -- but has no Material record to read stats or traits from, and
        // no color to tint with. The tool tier line needs the head Material too, so it's skipped
        // entirely rather than shown without a value.
        assertEquals(List.of(
                durabilityLine(120, 160),
                attackLine(3.0F),
                pierceLine(),
                slotsLine(3),
                statLine("tooltip.forgeweave.mining_speed", "4", SPEED_COLOR),
                Component.empty(),
                partName("stone", null, "pickaxe_head"),
                Component.empty(),
                partName("wood", null, "tool_binding"),
                Component.empty(),
                partName("wood", null, "tool_handle")),
                tooltip);
    }

    /**
     * M3.5 issue #401, upstream {@code ToolCore#getInformation} (ToolCore.java:297-311): the harvest
     * level and mining-speed lines are gated on {@code hasCategory(Category.HARVEST)}, and a bow --
     * whose only category is the {@code Category.LAUNCHER} {@code BowCore}'s constructor adds
     * (BowCore.java:64) -- does not have it. So a bow's Shift tier is durability, the three
     * {@code Category.LAUNCHER} lines, attack damage, modifier slots, then its part sections: no
     * {@code Mining Speed} and no {@code Tool Tier}, both of which it showed before this issue.
     * {@code info.addAttack()} is <em>not</em> gated, so the attack line stays.
     */
    @Test
    void detailedTooltipForABowOmitsTheHarvestStatsUpstreamGatesOnCategory() {
        ItemStack stack = assembledShortbow();

        List<Component> tooltip = new ArrayList<>();
        ToolTooltip.append(stack, null, true, 3.0F, tooltip);

        assertEquals(List.of(
                durabilityLine(120, 160),
                guiStat("drawspeed", "0.6", DRAWSPEED_COLOR),
                guiStat("range", "1", RANGE_COLOR),
                guiStat("bonus_damage", "2", BOW_DAMAGE_COLOR),
                attackLine(3.0F),
                slotsLine(3),
                Component.empty(),
                partName("stone", null, "bow_limb"),
                Component.empty(),
                partName("stone", null, "bow_limb"),
                Component.empty(),
                partName("wood", null, "bow_string")),
                tooltip);
    }

    /** The same three launcher lines ride the compact tier too -- upstream builds one list for both. */
    @Test
    void compactTooltipForABowShowsTheLauncherBlock() {
        ItemStack stack = assembledShortbow();

        List<Component> tooltip = new ArrayList<>();
        ToolTooltip.append(stack, null, false, 3.0F, tooltip);

        assertEquals(List.of(
                durabilityLine(120, 160),
                guiStat("drawspeed", "0.6", DRAWSPEED_COLOR),
                guiStat("range", "1", RANGE_COLOR),
                guiStat("bonus_damage", "2", BOW_DAMAGE_COLOR),
                attackLine(3.0F),
                slotsLine(3)),
                tooltip);
    }

    /**
     * A non-launcher is untouched by the gate above: the pickaxe keeps both harvest lines. Pins that
     * issue #401's carve-out is the bow's and not every tool's.
     */
    @Test
    void detailedTooltipStillShowsHarvestStatsForANonLauncher() {
        ItemStack stack = assembledPickaxe(40, List.of());

        List<Component> tooltip = new ArrayList<>();
        ToolTooltip.append(stack, registriesWithStoneAndWood(), true, 3.0F, tooltip);

        assertTrue(tooltip.contains(statLine("tooltip.forgeweave.mining_speed", "4", SPEED_COLOR)),
                "a pickaxe keeps its mining speed line");
        assertTrue(tooltip.contains(tierLine("stone")), "a pickaxe keeps its tool tier line");
    }

    /**
     * Parity audit T66: upstream {@code Mattock#getInformation} (Mattock.java:161-186) shows two
     * separate harvest-level lines -- "Axe Level" / "Shovel Level" -- read from each head's own
     * material, not the tool's single blended tier every other multi-head tool uses since issue #294.
     * A stone axe head paired with a wood shovel head must show "stone" for the axe line and
     * "wooden" for the shovel line, and never fall back to the generic {@code tierLine}.
     */
    @Test
    void detailedTooltipShowsSeparateAxeAndShovelLevelsForTheMattock() {
        ItemStack stack = assembledTool(ForgeweaveItems.TOOL_MATTOCK.get(), 40, List.of(),
                new ToolMaterials(STONE_ID, Optional.empty(), Optional.of(WOOD_ID),
                        List.of(WOOD_ID, STONE_ID, WOOD_ID)));

        List<Component> tooltip = new ArrayList<>();
        ToolTooltip.append(stack, registriesWithStoneAndWood(), true, 3.0F, tooltip);

        assertTrue(tooltip.contains(familyTierLine("tooltip.forgeweave.axe_level", "stone")),
                "the axe head's own tier, not the blended max");
        assertTrue(tooltip.contains(familyTierLine("tooltip.forgeweave.shovel_level", "wooden")),
                "the shovel head's own tier, not the blended max");
        assertTrue(tooltip.subList(0, tooltip.indexOf(Component.empty())).stream()
                        .noneMatch(line -> line.equals(tierLine("stone")) || line.equals(tierLine("wooden"))),
                "before the per-part sections, the mattock shows no generic single tool_tier line");
    }

    /**
     * The Tool Station's info panel is upstream's <em>same</em> list ({@code GuiToolStation#updateGUI}
     * calls {@code tool.getInformation(toolStack)}), so it drops the mining-speed row for a bow for
     * exactly the reason the item tooltip does, and in the same order.
     */
    @Test
    void stationPanelStatsForABowReplaceMiningSpeedWithTheLauncherBlock() {
        assertEquals(List.of(
                StationText.durabilityStat(120, 160),
                guiStat("drawspeed", "0.6", DRAWSPEED_COLOR),
                guiStat("range", "1", RANGE_COLOR),
                guiStat("bonus_damage", "2", BOW_DAMAGE_COLOR),
                guiStat("attack_damage", "3", ATTACK_COLOR)),
                StationText.toolStats(assembledShortbow()));
    }

    /** ... and a pickaxe's panel keeps it, in upstream's durability/mining-speed/attack order. */
    @Test
    void stationPanelStatsForANonLauncherKeepMiningSpeed() {
        assertEquals(List.of(
                StationText.durabilityStat(120, 160),
                guiStat("mining_speed", "4", SPEED_COLOR),
                guiStat("attack_damage", "3", ATTACK_COLOR),
                guiStat("attack_speed_total", "1.2", ATTACK_COLOR)),
                StationText.toolStats(assembledPickaxe(40, List.of())));
    }

    /** Issue #1338: the attack speed row is the tool type's attacks per second, the same number the attribute gives. */
    @Test
    void stationPanelShowsTheToolTypesAttackSpeed() {
        ItemStack stack = assembledTool(ForgeweaveItems.TOOL_BROADSWORD.get(), 0, List.of());

        List<Component> lines = StationText.toolStats(stack);
        assertTrue(lines.contains(guiStat("attack_speed_total", "1.6", ATTACK_COLOR)), () -> "got " + lines);
    }

    /**
     * Issue #424: the draw-speed line is what the bow <em>actually</em> draws at
     * ({@code BowItem#drawSpeed}), not the raw stat its limbs gave. Upstream 1.12 scales
     * {@code ProjectileLauncherNBT#drawSpeed} in place the moment haste is applied
     * ({@code ModHaste#applyEffect}'s {@code Category.LAUNCHER} branch), so its
     * {@code TooltipBuilder#addDrawSpeed} -- the same {@code drawTime / (20 * drawSpeed)} this line
     * is -- already reads the boosted number. Forgeweave scales on read instead (ADR-0004), which is
     * why the display has to ask for the scaled value. One full haste level is +10% draw speed, so
     * the shortbow's 0.6 s to full draw becomes 12 / (20 * 1.1) = 0.55.
     */
    @Test
    void launcherDrawSpeedLineFollowsHaste() {
        ItemStack stack = assembledShortbow();
        stack.set(ForgeweaveDataComponents.MODIFIERS.get(), List.of(new ModifierEntry(HASTE_ID, 50)));

        assertTrue(StationText.toolStats(stack).contains(guiStat("drawspeed", "0.55", DRAWSPEED_COLOR)),
                "the station panel shows the hasted draw time");

        List<Component> tooltip = new ArrayList<>();
        ToolTooltip.append(stack, null, false, 3.0F, tooltip);
        assertTrue(tooltip.contains(guiStat("drawspeed", "0.55", DRAWSPEED_COLOR)),
                "and so does the item tooltip");
    }

    /**
     * The other half of {@code BowItem#drawSpeed}: {@code TraitLightweight}'s launcher branch, at
     * issue #1114's +15%. Haste and lightweight together are 1.1 * 1.15 = 1.265, so
     * 12 / (20 * 1.265) = 0.47 (issue
     * #424 -- the playtest report was "redstone does not increase draw speed", and neither source
     * showed).
     */
    @Test
    void launcherDrawSpeedLineFollowsLightweightAndHasteTogether() {
        ItemStack stack = assembledShortbow();
        stack.set(ForgeweaveDataComponents.TRAITS.get(), List.of(LIGHTWEIGHT_TRAIT));
        assertTrue(StationText.toolStats(stack).contains(guiStat("drawspeed", "0.52", DRAWSPEED_COLOR)),
                "lightweight alone is +15%, so 12 / (20 * 1.15)");

        stack.set(ForgeweaveDataComponents.MODIFIERS.get(), List.of(new ModifierEntry(HASTE_ID, 50)));
        assertTrue(StationText.toolStats(stack).contains(guiStat("drawspeed", "0.47", DRAWSPEED_COLOR)),
                "and the two stack");
    }

    /**
     * Issue #424, part 2: upstream {@code ModHaste#getExtraInfo} (ModHaste.java:110-127) adds one
     * {@code modifier.haste.extra} line ({@code "Bonus-Speed: +%s"}) per category the tool has -- the
     * draw-speed bonus for a {@code Category.LAUNCHER}, the attack-speed bonus for a
     * {@code Category.WEAPON}. Forgeweave carries per-modifier detail on the panel row's hover
     * rather than as a panel line of its own, so that is where it goes.
     */
    @Test
    void hasteExtraInfoShowsTheDrawSpeedBonusOnALauncher() {
        assertEquals(List.of(bonusSpeedLine("10%")),
                StationText.modifierExtraInfo(assembledShortbow(), new ModifierEntry(HASTE_ID, 50)));
        assertEquals(List.of(bonusSpeedLine("50%")),
                StationText.modifierExtraInfo(assembledShortbow(), new ModifierEntry(HASTE_ID, 250)));
    }

    /** A modifier with no upstream {@code getExtraInfo} contributes no line, as the default does. */
    @Test
    void aModifierWithNoSpeedBonusHasNoExtraInfo() {
        assertEquals(List.of(), StationText.modifierExtraInfo(assembledShortbow(),
                new ModifierEntry(ResourceLocation.fromNamespaceAndPath("forgeweave", "soulbound"), 1)));
        assertEquals(List.of(), StationText.modifierExtraInfo(assembledPickaxe(40, List.of()),
                new ModifierEntry(HASTE_ID, 50)),
                "a pickaxe is neither WEAPON nor LAUNCHER upstream, so haste shows it nothing");
    }

    /** ... and the panel row's hover carries it under the modifier's own description. */
    @Test
    void theModifierRowHoverCarriesTheBonusSpeedLine() {
        ItemStack stack = assembledShortbow();
        stack.set(ForgeweaveDataComponents.MODIFIERS.get(), List.of(new ModifierEntry(HASTE_ID, 50)));

        HoverEvent hover = StationText.toolModifiers(stack).get(0).getStyle().getHoverEvent();
        assertTrue(hover != null && hover.getValue(HoverEvent.Action.SHOW_TEXT).toString()
                        .contains("modifier.forgeweave.haste.extra"),
                "the haste row explains its draw-speed bonus on hover");
    }

    /** #1600: Sharpness on a bow is on its arrows, so the panel moves it from the melee number to Trait Damage. */
    @Test
    void aBowsPanelShowsSharpnessAsTraitDamage() {
        ItemStack stack = assembledShortbow();
        List<Component> plain = StationText.toolStats(stack);
        assertTrue(plain.stream().noneMatch(line -> line.toString().contains("trait_damage")), () -> "got " + plain);
        stack.set(ForgeweaveDataComponents.MODIFIERS.get(),
                List.of(new ModifierEntry(ResourceLocation.fromNamespaceAndPath("forgeweave", "sharpness"), 72)));

        List<Component> sharp = StationText.toolStats(stack);
        assertEquals(1, sharp.stream().filter(line -> line.toString().contains("trait_damage")).count(), () -> "got " + sharp);
        assertEquals(plain, sharp.stream().filter(line -> !line.toString().contains("trait_damage")).toList());
    }

    private static Component bonusSpeedLine(String percent) {
        return Component.translatable("modifier.forgeweave.haste.extra", percent);
    }

    /**
     * A shortbow the way {@code ToolConstants#SHORTBOW} shapes it: two limbs and a string, no handle
     * slot, plus the {@code forgeweave:launcher_stats} component every assembled bow carries.
     */
    private static ItemStack assembledShortbow() {
        ItemStack stack = assembledTool(ForgeweaveItems.TOOL_SHORTBOW.get(), 40, List.of(),
                new ToolMaterials(STONE_ID, Optional.empty(), Optional.empty(),
                        List.of(STONE_ID, STONE_ID, WOOD_ID)));
        stack.set(ForgeweaveDataComponents.LAUNCHER_STATS.get(), new LauncherStats(1.0F, 1.0F, 2.0F));
        return stack;
    }

    /** Issue #254: the bare-tag tier mapping head-part tooltips use covers the whole vanilla ladder. */
    @Test
    void tierLineMapsEveryVanillaLadderTag() {
        for (String tier : List.of("wooden", "stone", "iron", "diamond", "netherite")) {
            assertEquals(
                    Optional.of(Component.translatable("tooltip.forgeweave.tool_tier").append(": ")
                            .append(Component.translatable("tooltip.forgeweave.tier." + tier))),
                    ToolTooltip.tierLine(incorrectForTool(tier)),
                    tier);
        }
    }

    /** Gold and modded tags are off the ladder: no line rather than a guessed tier (#254). */
    @Test
    void tierLineIsEmptyForGoldAndUnknownTags() {
        assertEquals(Optional.empty(), ToolTooltip.tierLine(incorrectForTool("gold")));
        assertEquals(Optional.empty(), ToolTooltip.tierLine(TagKey.create(Registries.BLOCK,
                ResourceLocation.fromNamespaceAndPath("somemod", "incorrect_for_osmium_tool"))));
    }

    @Test
    void toolItemAppendHoverTextWiresTheCompactTooltipByDefault() {
        ItemStack stack = assembledPickaxe(40, List.of());

        List<Component> tooltip = new ArrayList<>();
        ForgeweaveItems.TOOL_PICKAXE.get().appendHoverText(stack, Item.TooltipContext.EMPTY, tooltip, TooltipFlag.NORMAL);

        // TooltipFlag.NORMAL.hasShiftDown() is NeoForge's TooltipFlagExtension default (false off-client).
        assertEquals(List.of(durabilityLine(120, 160), attackLine(3.0F), pierceLine(), slotsLine(3)), tooltip);
    }

    /**
     * Issue #697: an ammo tool leads with upstream {@code TooltipBuilder#addAmmo}'s {@code Ammo: x/y}
     * ({@code ProjectileCore#getInformation}) and shows no durability line at all -- the raw
     * durability (10 per ammo) read as "each shot costs 10". 160 durability at 40 damage is 12/16,
     * floor division both sides.
     */
    @Test
    void ammoToolTooltipLeadsWithAmmoAndHidesTheDurabilityLine() {
        ItemStack stack = assembledTool(ForgeweaveItems.TOOL_SHURIKEN.get(), 40, List.of());

        List<Component> tooltip = new ArrayList<>();
        ToolTooltip.append(stack, null, true, 3.0F, tooltip);

        assertEquals(ammoLine(12, 16), tooltip.get(0));
        assertTrue(tooltip.stream().noneMatch(line -> line.toString().contains("tooltip.forgeweave.durability")),
                () -> "no durability line on an ammo tool, got " + tooltip);
    }

    /** {@code TooltipBuilder#addAmmo}'s {@code textIfEmpty}: a Broken ammo tool reads "Ammo: Empty". */
    @Test
    void brokenAmmoToolReadsAmmoEmpty() {
        ItemStack stack = assembledTool(ForgeweaveItems.TOOL_SHURIKEN.get(), 159, List.of());
        stack.set(ForgeweaveDataComponents.BROKEN.get(), true);

        List<Component> tooltip = new ArrayList<>();
        ToolTooltip.append(stack, null, false, 0.0F, tooltip);

        assertEquals(Component.translatable("tooltip.forgeweave.ammo.empty")
                .withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD), tooltip.get(0));
    }

    /** The station panel swaps the same line (#697): {@code GuiToolStation} shows {@code getInformation} too. */
    @Test
    void stationPanelStatsForAnAmmoToolLeadWithAmmo() {
        List<Component> lines = StationText.toolStats(assembledTool(ForgeweaveItems.TOOL_SHURIKEN.get(), 40, List.of()));

        assertEquals(ammoLine(12, 16), lines.get(0));
        assertTrue(lines.stream().noneMatch(line -> line.toString().contains("gui.forgeweave.stat.durability")),
                () -> "no durability row on an ammo tool's panel, got " + lines);
    }

    private static Component ammoLine(int current, int max) {
        return Component.translatable("tooltip.forgeweave.ammo",
                Component.literal(Integer.toString(current))
                        .withStyle(Style.EMPTY.withColor(StationText.durabilityColor((float) current / max))),
                Component.literal(Integer.toString(max)).withStyle(Style.EMPTY.withColor(StationText.DURABILITY_COLOR)));
    }

    private static ItemStack assembledPickaxe(int damage, List<ResourceLocation> traits) {
        return assembledTool(ForgeweaveItems.TOOL_PICKAXE.get(), damage, traits);
    }

    /** Issue #303: the warmace, same fixture shape -- {@link ToolTooltip} doesn't care which tool it is. */
    private static ItemStack assembledWarmace(int damage, List<ResourceLocation> traits) {
        return assembledTool(ForgeweaveItems.TOOL_WARMACE.get(), damage, traits);
    }

    private static ItemStack assembledTool(Item item, int damage, List<ResourceLocation> traits) {
        return assembledTool(item, damage, traits,
                new ToolMaterials(STONE_ID, Optional.of(WOOD_ID), Optional.of(WOOD_ID), List.of(STONE_ID, WOOD_ID, WOOD_ID)));
    }

    private static ItemStack assembledTool(Item item, int damage, List<ResourceLocation> traits,
            ToolMaterials materials) {
        ItemStack stack = new ItemStack(item);
        stack.set(ForgeweaveDataComponents.TOOL_MATERIALS.get(), materials);
        stack.set(ForgeweaveDataComponents.TOOL_STATS.get(), PICKAXE_STATS);
        stack.set(ForgeweaveDataComponents.TRAITS.get(), traits);
        stack.set(DataComponents.MAX_DAMAGE, PICKAXE_STATS.durability());
        stack.set(DataComponents.DAMAGE, damage);
        return stack;
    }

    private static HolderLookup.Provider registriesWithStoneAndWood() {
        MappedRegistry<Material> registry = new MappedRegistry<>(Material.REGISTRY, Lifecycle.stable());
        registry.register(ResourceKey.create(Material.REGISTRY, STONE_ID), stone(), RegistrationInfo.BUILT_IN);
        registry.register(ResourceKey.create(Material.REGISTRY, WOOD_ID), wood(), RegistrationInfo.BUILT_IN);
        return HolderLookup.Provider.create(Stream.of(registry.asLookup()));
    }

    private static Material stone() {
        return new Material(
                new Material.Head(120, 4.0F, 3.0F),
                new Material.Handle(0.5F, -50),
                20,
                incorrectForTool("stone"),
                new Material.Traits(List.of(CHEAP_TRAIT), List.of(CHEAPSKATE_TRAIT)),
                List.of(),
                Ingredient.of(Items.COBBLESTONE),
                STONE_COLOR);
    }

    private static Material wood() {
        return new Material(
                new Material.Head(35, 2.0F, 2.0F),
                new Material.Handle(1.0F, 25),
                15,
                incorrectForTool("wooden"),
                Material.Traits.general(ECOLOGICAL_TRAIT),
                List.of(),
                Ingredient.of(Items.STICK),
                WOOD_COLOR);
    }

    private static TagKey<Block> incorrectForTool(String tier) {
        return TagKey.create(Registries.BLOCK, ResourceLocation.withDefaultNamespace("incorrect_for_" + tier + "_tool"));
    }

    private static Component durabilityLine(int current, int max) {
        return Component.translatable("tooltip.forgeweave.durability")
                .append(": ")
                .append(Component.literal(Integer.toString(current))
                        .withStyle(Style.EMPTY.withColor(durabilityColor((float) current / max))))
                .append(Component.literal("/").withStyle(ChatFormatting.GRAY))
                .append(Component.literal(Integer.toString(max)).withStyle(Style.EMPTY.withColor(durabilityColor(1.0F))));
    }

    /** Upstream 1.12's "Modifiers: %d" line, shown while the tool still has slots free. */
    private static Component slotsLine(int free) {
        return Component.translatable("tooltip.forgeweave.modifier_slots", free)
                .withStyle(Style.EMPTY.withColor(MODIFIER_COLOR));
    }

    private static Component attackLine(float value) {
        return statLine("tooltip.forgeweave.attack_damage", formatNumber(value), ATTACK_COLOR);
    }

    private static Component levelNameLine(int level) {
        return Component.translatable("tooltip.forgeweave.level")
                .append(": ")
                .append(dev.gkissel.forgeweave.tool.ToolLevelName.name(level));
    }

    private static Component xpLine(int xp, int needed) {
        return Component.translatable("tooltip.forgeweave.xp")
                .append(": ")
                .append(Component.literal(xp + " / " + needed));
    }

    private static Component statLine(String key, String value, TextColor color) {
        return Component.translatable(key).append(": ").append(Component.literal(value).withStyle(Style.EMPTY.withColor(color)));
    }

    /**
     * The M1 pickaxe innate line every {@code assembledPickaxe} stack now carries (issue #164):
     * same name-colon-description shape as {@link #traitLine}, but gold and not keyed by material.
     */
    private static Component pierceLine() {
        return Component.translatable("tooltip.forgeweave.innate.pierce.name")
                .withStyle(ChatFormatting.GOLD)
                .append(Component.literal(": ").withStyle(ChatFormatting.GRAY))
                .append(Component.translatable("tooltip.forgeweave.innate.pierce.description").withStyle(ChatFormatting.GRAY));
    }

    /** Issue #303's warmace innate line, same shape as {@link #pierceLine()}. */
    private static Component smashLine() {
        return Component.translatable("tooltip.forgeweave.innate.smash.name")
                .withStyle(ChatFormatting.GOLD)
                .append(Component.literal(": ").withStyle(ChatFormatting.GRAY))
                .append(Component.translatable("tooltip.forgeweave.innate.smash.description").withStyle(ChatFormatting.GRAY));
    }

    /** Issue #380's section heading: "&lt;Material&gt; &lt;Part&gt;", underlined, in the material's color. */
    private static Component partName(String material, TextColor color, String partId) {
        Style style = Style.EMPTY.withUnderlined(true);
        MutableComponent name = Component.translatable("material.forgeweave." + material);
        return Component.translatable("tooltip.forgeweave.part_name",
                        color == null ? name : name.withStyle(Style.EMPTY.withColor(color)),
                        Component.translatable("item.forgeweave." + partId))
                .withStyle(color == null ? style : style.withColor(color));
    }

    /** A {@code StationText#stat} line, the shape the per-part sections reuse (issue #380). */
    /**
     * A stat row as {@code StationText#stat} builds it, hover text included: issue #376 hung each
     * row's {@code .desc} key on it as a SHOW_TEXT event for the station panels. Inert in an item
     * tooltip, which renders no hover events, but it is part of the component all the same.
     */
    private static Component guiStat(String key, String value, TextColor color) {
        MutableComponent line = Component.translatable("gui.forgeweave.stat." + key,
                Component.literal(value).withStyle(Style.EMPTY.withColor(color)));
        Component hover = line.copy().append("\n").append(
                Component.translatable("gui.forgeweave.stat." + key + ".desc").withStyle(ChatFormatting.GRAY));
        return line.withStyle(style -> style.withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, hover)));
    }

    private static Component tierLine(String tier) {
        return Component.translatable("tooltip.forgeweave.tool_tier").append(": ")
                .append(Component.translatable("tooltip.forgeweave.tier." + tier));
    }

    /** The mattock's per-family line -- see {@link ToolTooltip#familyTierLine}. */
    private static Component familyTierLine(String key, String tier) {
        return Component.translatable(key).append(": ")
                .append(Component.translatable("tooltip.forgeweave.tier." + tier));
    }

    private static Component traitLine(String path, TextColor color) {
        return traitLine(path, color, TraitFamilies.of(ResourceLocation.fromNamespaceAndPath("forgeweave", path)));
    }

    /**
     * The same line, built the way {@code TraitFamilies} builds it: a family's rung renders the
     * family's own keys with that rung's numbers interpolated (issue #1103).
     */
    private static Component traitLine(String path, TextColor color, @Nullable TraitFamilies.Rung rung) {
        String base = rung == null ? path : rung.family();
        Object[] args = rung == null ? new Object[0] : rung.descriptionArgs().toArray();
        return Component.translatable("trait.forgeweave." + base + ".name")
                .withStyle(Style.EMPTY.withColor(color))
                .append(Component.literal(": ").withStyle(ChatFormatting.GRAY))
                .append(Component.translatable("trait.forgeweave." + base + ".description", args)
                        .withStyle(ChatFormatting.GRAY));
    }

    /** Mirrors {@code ToolTooltip#durabilityColor}: upstream's {@code CustomFontColor#valueToColorCode}. */
    private static TextColor durabilityColor(float ratio) {
        float hue = Mth.clamp(ratio / 3f, 0.01f, 0.5f);
        return TextColor.fromRgb(Color.HSBtoRGB(hue, 0.65f, 0.8f) & 0xFFFFFF);
    }

    private static String formatNumber(float value) {
        return value == Math.rint(value) ? Integer.toString((int) value) : String.valueOf(value);
    }
}
