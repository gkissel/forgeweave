package dev.gkissel.forgeweave.data;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.TreeSet;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Stream;

import com.mojang.serialization.Codec;

import net.minecraft.advancements.Advancement;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.advancements.AdvancementRequirements;
import net.minecraft.advancements.AdvancementType;
import net.minecraft.advancements.triggers.CriteriaTriggers;
import net.minecraft.advancements.triggers.Criterion;
import net.minecraft.advancements.triggers.CriterionTrigger;
import net.minecraft.advancements.predicates.BlockPredicate;
import net.minecraft.advancements.predicates.DataComponentMatchers;
import net.minecraft.advancements.triggers.DefaultBlockInteractionTrigger;
import net.minecraft.advancements.predicates.entity.EntityEquipmentPredicate;
import net.minecraft.advancements.predicates.entity.EntityPredicate;
import net.minecraft.advancements.triggers.InventoryChangeTrigger;
import net.minecraft.advancements.predicates.ItemPredicate;
import net.minecraft.advancements.predicates.LocationPredicate;
import net.minecraft.advancements.triggers.PlayerTrigger;
import net.minecraft.advancements.predicates.StatePropertiesPredicate;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.CachedOutput;
import net.minecraft.data.DataProvider;
import net.minecraft.data.PackOutput;
import net.minecraft.data.metadata.PackMetadataGenerator;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.OverlayMetadataSection;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.metadata.pack.PackFormat;
import net.minecraft.server.packs.metadata.pack.PackMetadataSection;
import net.minecraft.tags.TagKey;
import net.minecraft.util.InclusiveRange;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.storage.loot.predicates.LocationCheck;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;

import net.neoforged.neoforge.common.conditions.ConditionalOps;
import net.neoforged.neoforge.common.conditions.ICondition;
import net.neoforged.neoforge.common.conditions.NotCondition;
import net.neoforged.neoforge.common.conditions.WithConditions;
import net.neoforged.neoforge.common.data.GeneratingOverlayMetadataSection;
import net.neoforged.neoforge.registries.DeferredHolder;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.advancement.ForgeweaveCriteriaTriggers;
import dev.gkissel.forgeweave.advancement.HeadMaterialPredicate;
import dev.gkissel.forgeweave.advancement.SimpleForgeweaveTrigger;
import dev.gkissel.forgeweave.block.ForgeweaveBlocks;
import dev.gkissel.forgeweave.block.SmelteryControllerBlock;
import dev.gkissel.forgeweave.config.ForgeweaveConfigCondition;
import dev.gkissel.forgeweave.fluid.ForgeweaveFluids;
import dev.gkissel.forgeweave.item.ForgeweaveDataComponents;
import dev.gkissel.forgeweave.item.ForgeweaveItems;
import dev.gkissel.forgeweave.menu.ToolAssemblyRecipes;
import dev.gkissel.forgeweave.tool.ToolMaterials;

/**
 * The advancement tree, generated as datapack JSON the same way {@code ForgeweaveRecipeProvider}
 * generates recipes (ADR-0002). One tab, one path through the mod: the guide book, the workshop, a
 * first tool, the smeltery, an iron head, then the guide book's mining ladder
 * ({@code book/ladder/mining.json}) up to truesteel. Everything else hangs off the step that makes it
 * possible.
 *
 * <pre>
 * root (guide book)
 * |- gadgets/drying -> gadgets/moms_spaghetti
 * |- gadgets/slimesling -> gadgets/slime_boots
 * '- tools/pattern -> part_builder -> tool_station -> first_tool
 *      |- tools/repair -> tools/part_exchange
 *      |- smeltery/first_modifier -> leveling/first_level
 *      |    '- smeltery/combat_modifier -> modifiers/slots_filled
 *      |- armor/first_piece -> armor/shield
 *      |    '- armor/full_set -> armor/leveled, armor/heavy_set
 *      |- ranged/bow -> ranged/battlesign, melee/polearm
 *      '- smeltery/root -> build_smeltery -> seared_furnace, seared_reservoir
 *           '- first_melt -> melted_creature
 *                '- first_cast -> cast, caster -> alloy_caster, caster_hub
 *                     |- core_tier -> end_core -> deep_core
 *                     |- hotter_fuel -> energized
 *                     |- first_alloy -> alloys/deep
 *                     |- forge -> large_tool -> emboss
 *                     '- mining/iron_head -> obsidian_head -> cobalt_and_ardite -> manyullyn
 *                          -> hardcinder -> glowveil -> warspar_and_hollowstone -> sunsteel
 *                          -> resonite -> alloys/deepest
 * </pre>
 *
 * <p><b>An id never changes.</b> {@code PlayerAdvancements} keys progress by advancement id and
 * criterion name, and re-parenting touches neither, so a world keeps what it earned however the tree
 * moves. That is why some ids no longer sit in the folder their branch suggests.
 *
 * <h2>Content that is switched off</h2>
 *
 * <p>A step whose content a config toggle turns off must not load, and vanilla drops every
 * advancement whose parent did not load. Two rules keep the rest of the tree standing:
 *
 * <ul>
 *   <li>{@link Node#needs} gates a step on a toggle, and every step below it inherits the gate.
 *   <li>{@link Node#whenOff} names the parent a step takes instead while a toggle above it is off. It
 *       lifts that gate for the step and all below it. An advancement file holds one parent, so the
 *       second one goes in a pack overlay, a folder {@code pack.mcmeta} adds only while the toggle is
 *       off.
 * </ul>
 *
 * <p>Both are {@link ForgeweaveConfigCondition}s read when the datapack loads, so a toggle changed in
 * a running world reaches the tree on {@code /reload}. {@code AdvancementTreeTest} walks every
 * combination of toggles.
 *
 * <h2>Criteria</h2>
 *
 * <p>Vanilla triggers wherever one fits: {@code inventory_changed} for owning a thing,
 * {@code default_block_use} for opening a formed structure, {@code location} for wearing one. The
 * steps none of them can see use {@link ForgeweaveCriteriaTriggers}. All of them fire on the server.
 *
 * <p>Titles and descriptions follow vanilla's {@code advancements.<namespace>.<path>.title} keys (see
 * {@code ForgeweaveLanguageProvider}). The background is vanilla's stone.
 */
public final class ForgeweaveAdvancementProvider implements DataProvider {
    private static final String ROOT_BACKGROUND = "gui/advancements/backgrounds/stone";

    /** The shape 26.3's registry loader reads: vanilla's advancement with {@code neoforge:conditions} beside it. */
    private static final Codec<Optional<WithConditions<Advancement>>> CONDITIONAL_CODEC =
            ConditionalOps.createConditionalCodecWithConditions(Advancement.CODEC);

    private static final String MELEE = "meleeWeapons";
    private static final String RANGED = "rangedWeapons";
    private static final String ARMOR = "armor";
    private static final String GADGETS = "gadgets";
    private static final String SMELTERY = "smeltery";
    private static final String MODIFIERS = "modifiers";
    private static final String LEVELING = "toolLeveling";
    private static final String ENERGIZED_TANK = "energizedTank";
    private static final String SEARED_CASTER = "searedCaster";
    private static final String TRACK_B_MATERIALS = "trackBMaterials";
    private static final String TRACK_B_ORES = "genTrackBOres";

    private final PackOutput output;
    private final CompletableFuture<HolderLookup.Provider> registries;
    /** What 26.1's item and block predicates resolve their tags against; {@link #run} sets both. */
    private HolderGetter<Item> items;
    private HolderGetter<Block> blocks;

    public ForgeweaveAdvancementProvider(PackOutput output, CompletableFuture<HolderLookup.Provider> registries) {
        this.output = output;
        this.registries = registries;
    }

    @Override
    public CompletableFuture<?> run(CachedOutput cache) {
        return registries.thenCompose(lookup -> {
            items = lookup.lookupOrThrow(Registries.ITEM);
            blocks = lookup.lookupOrThrow(Registries.BLOCK);
            List<Node> tree = tree();
            List<CompletableFuture<?>> writes = new ArrayList<>();
            TreeSet<String> overlaid = new TreeSet<>();
            for (Node node : tree) {
                writes.add(write(cache, lookup, output, node, node.parent));
                node.fallbacks.forEach((toggle, parent) -> {
                    overlaid.add(toggle);
                    PackOutput overlay = new PackOutput(output.getOutputFolder().resolve(overlayFolder(toggle)));
                    writes.add(write(cache, lookup, overlay, node, parent));
                });
            }
            writes.add(packMetadata(overlaid).run(cache));
            return CompletableFuture.allOf(writes.toArray(CompletableFuture[]::new));
        });
    }

    @Override
    public String getName() {
        return "Forgeweave Advancements";
    }

    private static CompletableFuture<?> write(CachedOutput cache, HolderLookup.Provider lookup, PackOutput output,
            Node node, Node parent) {
        List<ICondition> conditions = node.gates.stream().<ICondition>map(ForgeweaveConfigCondition::new).toList();
        return DataProvider.saveStable(cache, lookup, CONDITIONAL_CODEC,
                Optional.of(new WithConditions<>(conditions, node.build(parent))),
                output.createRegistryElementsPathProvider(Registries.ADVANCEMENT).json(node.id));
    }

    /**
     * Every pack format from 82 up. The game reads {@code pack.mcmeta} once as a resource pack and once
     * as a data pack, and 82 is the first format where neither reading wants the pre-1.21.9 fields.
     */
    private static final InclusiveRange<PackFormat> ANY_FORMAT = new InclusiveRange<>(
            PackFormat.of(PackFormat.lastPreMinorVersion(PackType.SERVER_DATA) + 1),
            PackFormat.of(Integer.MAX_VALUE, Integer.MAX_VALUE));

    /** The mod's own {@code pack.mcmeta}, which it needs only to switch the overlays on. */
    private PackMetadataGenerator packMetadata(TreeSet<String> overlaid) {
        List<WithConditions<OverlayMetadataSection.OverlayEntry>> entries = overlaid.stream()
                .map(toggle -> new WithConditions<>(
                        new OverlayMetadataSection.OverlayEntry(ANY_FORMAT, overlayFolder(toggle)),
                        new NotCondition(new ForgeweaveConfigCondition(toggle))))
                .toList();
        return new PackMetadataGenerator(output)
                .add(PackMetadataSection.SERVER_TYPE,
                        new PackMetadataSection(Component.literal(Forgeweave.MODID), ANY_FORMAT))
                .add(GeneratingOverlayMetadataSection.neoforgeType(PackType.SERVER_DATA),
                        new GeneratingOverlayMetadataSection(entries));
    }

    /** {@code rangedWeapons} is {@code without_ranged_weapons}. */
    private static String overlayFolder(String toggle) {
        return "without_" + toggle.replaceAll("([A-Z])", "_$1").toLowerCase(Locale.ROOT);
    }

    /** Every step, each after its parent. */
    private List<Node> tree() {
        List<Node> nodes = new ArrayList<>();
        Node root = new Node(nodes, null, "root", "guide_book", new ItemStackTemplate(ForgeweaveItems.GUIDE_BOOK.get()), AdvancementType.TASK)
                .criterion("guide_book", owns(ForgeweaveItems.GUIDE_BOOK.get()));
        gadgets(root);
        Node firstTool = workshop(root);
        toolCare(firstTool);
        armor(firstTool);
        weapons(firstTool);
        Node searedBrick = firstTool.owning("smeltery/root", "smeltery_root", ForgeweaveItems.SEARED_BRICK);
        ladder(searedBrick, smeltery(searedBrick));
        return nodes;
    }

    /** The two side branches that need no tool at all. */
    private void gadgets(Node root) {
        root.task("gadgets/drying", "drying", ForgeweaveItems.BEEF_JERKY).needs(GADGETS)
                .fires(ForgeweaveCriteriaTriggers.ITEM_DRIED)
                .challenge("gadgets/moms_spaghetti", "moms_spaghetti", ForgeweaveItems.MOMS_SPAGHETTI)
                .criterion("has_item", owns(ForgeweaveItems.MOMS_SPAGHETTI));

        root.task("gadgets/slimesling", "slimesling", ForgeweaveItems.SLIME_SLING).needs(GADGETS)
                .criterion("has_item", owns(anyOf(ForgeweaveItems.slimeSlings().stream()
                        .map(sling -> (ItemLike) sling.item()).toArray(ItemLike[]::new))))
                // The boots are not one of the gadgets toggle's items, so they outlive it.
                .task("gadgets/slime_boots", "slime_boots", ForgeweaveItems.SLIME_BOOTS).whenOff(GADGETS, root)
                .criterion("worn", PlayerTrigger.TriggerInstance.located(EntityPredicate.Builder.entity()
                        .equipment(EntityEquipmentPredicate.Builder.equipment().feet(anyOf(ForgeweaveItems.SLIME_BOOTS)))));
    }

    /** The start of the path: pattern, Part Builder, Tool Station, first tool. */
    private Node workshop(Node root) {
        return root.owning("tools/pattern", "pattern", ForgeweaveItems.PATTERN_BLANK)
                .owning("tools/part_builder", "part_builder", ForgeweaveItems.PART_BUILDER)
                .owning("tools/tool_station", "tool_station", ForgeweaveItems.TOOL_STATION)
                .goal("tools/first_tool", "first_tool", tool(ForgeweaveItems.TOOL_PICKAXE, "stone", "wood", "wood"))
                .fires(ForgeweaveCriteriaTriggers.TOOL_ASSEMBLED);
    }

    /** What one tool can go through: repair, a swapped part, modifiers and levels. */
    private void toolCare(Node firstTool) {
        firstTool.task("tools/repair", "repair", ForgeweaveItems.PART_SHARPENING_KIT)
                .fires(ForgeweaveCriteriaTriggers.TOOL_REPAIRED)
                .task("tools/part_exchange", "part_exchange", part(ForgeweaveItems.PART_PICKAXE_HEAD, "iron"))
                .fires(ForgeweaveCriteriaTriggers.PART_EXCHANGED);

        Node firstModifier = firstTool.task("smeltery/first_modifier", "first_modifier", ForgeweaveItems.EXTRA_MODIFIER)
                .needs(MODIFIERS)
                .fires(ForgeweaveCriteriaTriggers.FIRST_MODIFIER);
        firstModifier.task("smeltery/combat_modifier", "combat_modifier", Items.QUARTZ)
                .fires(ForgeweaveCriteriaTriggers.COMBAT_MODIFIER_APPLIED)
                .challenge("modifiers/slots_filled", "slots_filled", Items.DIAMOND)
                .fires(ForgeweaveCriteriaTriggers.MODIFIER_SLOTS_FILLED);
        firstModifier.goal("leveling/first_level", "first_level", new ItemStackTemplate(Items.EXPERIENCE_BOTTLE))
                .needs(LEVELING).whenOff(MODIFIERS, firstTool)
                .fires(ForgeweaveCriteriaTriggers.TOOL_LEVEL_UP);
    }

    private void armor(Node firstTool) {
        Node firstPiece = firstTool.task("armor/first_piece", "armor_piece", tool(ForgeweaveItems.ARMOR_HELMET, "iron", "iron"))
                .needs(ARMOR)
                .criterion("armor_piece", owns(anyOf(
                        ForgeweaveItems.ARMOR_HELMET, ForgeweaveItems.ARMOR_CHESTPLATE,
                        ForgeweaveItems.ARMOR_LEGGINGS, ForgeweaveItems.ARMOR_BOOTS,
                        ForgeweaveItems.ARMOR_HEAVY_HELMET, ForgeweaveItems.ARMOR_HEAVY_CHESTPLATE,
                        ForgeweaveItems.ARMOR_HEAVY_LEGGINGS, ForgeweaveItems.ARMOR_HEAVY_BOOTS)));

        // Four criteria, one per slot, each satisfied by either weight -- the light set is a Tool
        // Station build and the heavy set a Tool Forge one (#1006), and a mixed set is a real loadout.
        Node fullSet = firstPiece.goal("armor/full_set", "armor_set", tool(ForgeweaveItems.ARMOR_CHESTPLATE, "iron", "iron"))
                .criterion("helmet", owns(anyOf(ForgeweaveItems.ARMOR_HELMET, ForgeweaveItems.ARMOR_HEAVY_HELMET)))
                .criterion("chestplate", owns(anyOf(ForgeweaveItems.ARMOR_CHESTPLATE, ForgeweaveItems.ARMOR_HEAVY_CHESTPLATE)))
                .criterion("leggings", owns(anyOf(ForgeweaveItems.ARMOR_LEGGINGS, ForgeweaveItems.ARMOR_HEAVY_LEGGINGS)))
                .criterion("boots", owns(anyOf(ForgeweaveItems.ARMOR_BOOTS, ForgeweaveItems.ARMOR_HEAVY_BOOTS)));
        fullSet.challenge("armor/leveled", "armor_level", tool(ForgeweaveItems.ARMOR_BOOTS, "iron", "iron"))
                .needs(LEVELING)
                .fires(ForgeweaveCriteriaTriggers.ARMOR_LEVEL_UP);
        fullSet.goal("armor/heavy_set", "heavy_set", tool(ForgeweaveItems.ARMOR_HEAVY_CHESTPLATE, "iron", "iron", "iron"))
                .criterion("helmet", owns(ForgeweaveItems.ARMOR_HEAVY_HELMET))
                .criterion("chestplate", owns(ForgeweaveItems.ARMOR_HEAVY_CHESTPLATE))
                .criterion("leggings", owns(ForgeweaveItems.ARMOR_HEAVY_LEGGINGS))
                .criterion("boots", owns(ForgeweaveItems.ARMOR_HEAVY_BOOTS));

        // A shield is a melee weapon to the config, so it stays when armor goes.
        firstPiece.task("armor/shield", "shield", tool(ForgeweaveItems.TOOL_SHIELD, "iron", "iron", "iron"))
                .needs(MELEE).whenOff(ARMOR, firstTool)
                .criterion("has_item", owns(ForgeweaveItems.TOOL_SHIELD));
    }

    private void weapons(Node firstTool) {
        Node bow = firstTool.task("ranged/bow", "bow", tool(ForgeweaveItems.TOOL_SHORTBOW, "wood", "wood", "string"))
                .needs(RANGED)
                .criterion("bow", owns(anyOf(ForgeweaveItems.TOOL_SHORTBOW,
                        ForgeweaveItems.TOOL_LONGBOW, ForgeweaveItems.TOOL_CROSSBOW)));
        bow.task("ranged/battlesign", "battlesign", tool(ForgeweaveItems.TOOL_BATTLESIGN, "wood", "iron"))
                .needs(MELEE).whenOff(RANGED, firstTool)
                .criterion("has_item", owns(ForgeweaveItems.TOOL_BATTLESIGN));
        bow.task("melee/polearm", "polearm", tool(ForgeweaveItems.TOOL_SPEAR, "wood", "iron", "iron"))
                .needs(MELEE).whenOff(RANGED, firstTool)
                .criterion("has_item", owns(anyOf(ForgeweaveItems.TOOL_SPEAR,
                        ForgeweaveItems.TOOL_HALBERD, ForgeweaveItems.TOOL_GLAIVE, ForgeweaveItems.TOOL_TRIDENT)));
    }

    /** From the seared brick to the first cast part, which it returns, and the branches that grow on the way. */
    private Node smeltery(Node searedBrick) {
        Node build = searedBrick.task("smeltery/build_smeltery", "build_smeltery", ForgeweaveItems.STANDARD_CORE)
                .needs(SMELTERY)
                .fires(ForgeweaveCriteriaTriggers.SMELTERY_FORMED);
        build.task("smeltery/seared_furnace", "seared_furnace", ForgeweaveItems.SEARED_FURNACE_CONTROLLER)
                .criterion("formed", opensFormed(ForgeweaveBlocks.SEARED_FURNACE_CONTROLLER.get()));
        // The Seared Reservoir only stores fluid, so it still works while the smeltery toggle is off.
        build.task("smeltery/seared_reservoir", "seared_reservoir", ForgeweaveItems.SEARED_RESERVOIR_CONTROLLER)
                .whenOff(SMELTERY, searedBrick)
                .criterion("formed", opensFormed(ForgeweaveBlocks.SEARED_RESERVOIR_CONTROLLER.get()));

        Node firstMelt = build.task("smeltery/first_melt", "first_melt", Items.RAW_IRON)
                .fires(ForgeweaveCriteriaTriggers.FIRST_MELT);
        firstMelt.task("smeltery/melted_creature", "melted_creature", ForgeweaveFluids.BLOOD.bucket().get())
                .fires(ForgeweaveCriteriaTriggers.ENTITY_MELTED);

        Node firstCast = firstMelt.task("smeltery/first_cast", "first_cast", ForgeweaveItems.CAST_INGOT)
                .fires(ForgeweaveCriteriaTriggers.FIRST_CAST);
        firstCast.task("smeltery/cast", "cast", ForgeweaveItems.CAST_PICKAXE_HEAD)
                .criterion("cast", owns(tagged(ForgeweaveItemTagsProvider.CASTS_GOLD)));
        Node caster = firstCast.task("smeltery/caster", "hands_off", ForgeweaveItems.SEARED_CASTER).needs(SEARED_CASTER)
                .fires(ForgeweaveCriteriaTriggers.CASTER_CAST);
        caster.task("smeltery/alloy_caster", "mixed_inside", ForgeweaveItems.ALLOY_CASTER)
                .fires(ForgeweaveCriteriaTriggers.ALLOY_CASTER_CAST);
        caster.task("smeltery/caster_hub", "one_door", ForgeweaveItems.CASTER_HUB)
                .fires(ForgeweaveCriteriaTriggers.CASTER_HUB_INSERT);

        cores(firstCast);

        // The four rungs above lava (1300) on ForgeweaveFluids' own fuel ladder. A bucket, because
        // every molten fluid is bucketable (#286) and a seared tank fills one both ways -- there is no
        // vanilla criterion for "this smeltery is burning something hotter".
        firstCast.task("smeltery/hotter_fuel", "hotter_fuel", ForgeweaveFluids.BLAZING_BLOOD.bucket().get())
                .criterion("hotter_fuel", owns(anyOf(
                        ForgeweaveFluids.BLAZING_BLOOD.bucket().get(), ForgeweaveFluids.MOLTEN_MAGMA.bucket().get(),
                        ForgeweaveFluids.BRIMSPAR.bucket().get(), ForgeweaveFluids.PYREALLOY.bucket().get())))
                .task("smeltery/energized", "energized", ForgeweaveItems.ENERGIZED_TANK).needs(ENERGIZED_TANK)
                .fires(ForgeweaveCriteriaTriggers.MELTED_WITH_ENERGY);

        // Icon only: which metals are two alloys deep is whatever the alloy_recipe graph says today
        // (AlloyDepths), and the tag is what decides the criterion.
        firstCast.task("smeltery/first_alloy", "first_alloy", ForgeweaveItems.INGOT_ROSE_GOLD)
                .fires(ForgeweaveCriteriaTriggers.FIRST_ALLOY)
                .goal("alloys/deep", "deep_alloy", new ItemStackTemplate(ForgeweaveItems.trackBAlloyIngot("tideiron").get()))
                .needs(TRACK_B_MATERIALS)
                .criterion("deep_alloy", owns(tagged(ForgeweaveItemTagsProvider.ALLOYS_DEEP)));

        firstCast.task("smeltery/forge", "forge", ForgeweaveItems.TOOL_FORGE).whenOff(SMELTERY, searedBrick)
                .criterion("has_item", owns(ForgeweaveItems.TOOL_FORGE))
                .task("smeltery/large_tool", "large_tool", tool(ForgeweaveItems.TOOL_HAMMER, "wood", "iron", "iron", "iron"))
                .fires(ForgeweaveCriteriaTriggers.LARGE_TOOL_ASSEMBLED)
                .task("smeltery/emboss", "emboss", part(ForgeweaveItems.PART_TOUGH_BINDING, "iron")).needs(MODIFIERS)
                .fires(ForgeweaveCriteriaTriggers.FIRST_EMBOSSMENT);
        return firstCast;
    }

    /**
     * The three better cores. A core turns into the next one where it stands (#845), so a player may
     * never hold one: opening a smeltery that has it counts as well.
     */
    private void cores(Node firstCast) {
        firstCast.goal("smeltery/core_tier", "core_tier", new ItemStackTemplate(ForgeweaveItems.NETHER_CORE.get()))
                .criterion("hotter_core", owns(anyOf(ForgeweaveItems.NETHER_CORE,
                        ForgeweaveItems.END_CORE, ForgeweaveItems.DEEP_CORE)))
                .criterion("formed", opensFormed(ForgeweaveBlocks.NETHER_CORE.get(),
                        ForgeweaveBlocks.END_CORE.get(), ForgeweaveBlocks.DEEP_CORE.get()))
                .anyCriterion()
                .goal("smeltery/end_core", "end_core", new ItemStackTemplate(ForgeweaveItems.END_CORE.get()))
                .criterion("has_item", owns(anyOf(ForgeweaveItems.END_CORE, ForgeweaveItems.DEEP_CORE)))
                .criterion("formed", opensFormed(ForgeweaveBlocks.END_CORE.get(), ForgeweaveBlocks.DEEP_CORE.get()))
                .anyCriterion()
                .challenge("smeltery/deep_core", "deep_core", ForgeweaveItems.DEEP_CORE)
                .criterion("has_item", owns(ForgeweaveItems.DEEP_CORE))
                .criterion("formed", opensFormed(ForgeweaveBlocks.DEEP_CORE.get()))
                .anyCriterion();
    }

    /**
     * The guide book's mining ladder, one step per head or ore. Each head mines the ore after it.
     * Manyullyn is where 1.12 stopped, so the classic preset ends the path there.
     */
    private void ladder(Node searedBrick, Node firstCast) {
        firstCast.goal("mining/iron_head", "iron_head", tool(ForgeweaveItems.TOOL_PICKAXE, "iron", "wood", "wood"))
                .criterion("has_item", owns(anyToolWithHead("iron")))
                // An iron head has to be cast. An obsidian one can be cut at the Part Builder.
                .task("mining/obsidian_head", "obsidian_head", tool(ForgeweaveItems.TOOL_PICKAXE, "obsidian", "wood", "wood"))
                .whenOff(SMELTERY, searedBrick)
                .criterion("has_item", owns(anyToolWithHead("obsidian")))
                .task("mining/cobalt_and_ardite", "cobalt_and_ardite", ForgeweaveItems.RAW_COBALT)
                .criterion("cobalt", owns(anyOf(ForgeweaveItems.RAW_COBALT, ForgeweaveItems.COBALT_ORE)))
                .criterion("ardite", owns(anyOf(ForgeweaveItems.RAW_ARDITE, ForgeweaveItems.ARDITE_ORE)))
                .goal("mining/manyullyn", "manyullyn", new ItemStackTemplate(ForgeweaveItems.INGOT_MANYULLYN.get())).needs(SMELTERY)
                .criterion("has_item", owns(tagged(common("ingots/manyullyn"))))
                .task("mining/hardcinder", "hardcinder", ForgeweaveItems.trackBRawItem("hardcinder"))
                .needs(TRACK_B_MATERIALS).needs(TRACK_B_ORES)
                .criterion("has_item", owns(ore("hardcinder")))
                .goal("mining/glowveil", "glowveil", new ItemStackTemplate(ForgeweaveItems.trackBAlloyIngot("glowveil").get()))
                .criterion("has_item", owns(tagged(common("ingots/glowveil"))))
                .task("mining/warspar_and_hollowstone", "warspar_and_hollowstone", ForgeweaveItems.trackBRawItem("warspar"))
                .criterion("warspar", owns(ore("warspar")))
                .criterion("hollowstone", owns(ore("hollowstone")))
                .goal("mining/sunsteel", "sunsteel", new ItemStackTemplate(ForgeweaveItems.trackBAlloyIngot("sunsteel").get()))
                .criterion("has_item", owns(tagged(common("ingots/sunsteel"))))
                .task("mining/resonite", "resonite", ForgeweaveItems.trackBRawItem("resonite"))
                .criterion("has_item", owns(ore("resonite")))
                // Truesteel alone, not every three-step alloy: sunsteel is one too, and it is two steps back.
                .challenge("alloys/deepest", "deepest_alloy", ForgeweaveItems.trackBAlloyIngot("truesteel"))
                .criterion("deepest_alloy", owns(tagged(common("ingots/truesteel"))));
    }

    /** An assembled tool or armor piece for an icon, made of {@code materials} in its slot order. */
    private static ItemStackTemplate tool(ItemLike item, String... materials) {
        ToolAssemblyRecipes.Entry entry = ToolAssemblyRecipes.ENTRIES.stream()
                .filter(candidate -> candidate.tool().get() == item.asItem()).findFirst().orElseThrow();
        return icon(item, ForgeweaveDataComponents.TOOL_MATERIALS.get(), ToolMaterials.of(entry.constants().parts(),
                Stream.of(materials).map(ForgeweaveAdvancementProvider::id).toList()));
    }

    private static ItemStackTemplate part(ItemLike item, String material) {
        return icon(item, ForgeweaveDataComponents.MATERIAL.get(), id(material));
    }

    /** Datagen runs before 26.1 binds item components, so an icon is a template and never a stack. */
    private static <T> ItemStackTemplate icon(ItemLike item, DataComponentType<T> type, T value) {
        return new ItemStackTemplate(item.asItem(), DataComponentPatch.builder().set(type, value).build());
    }

    /** One {@code items} predicate satisfied by any of {@code items} -- an OR inside a single criterion. */
    private ItemPredicate.Builder anyOf(ItemLike... items) {
        return ItemPredicate.Builder.item().of(this.items, items);
    }

    private ItemPredicate.Builder tagged(TagKey<Item> tag) {
        return ItemPredicate.Builder.item().of(items, tag);
    }

    private ItemPredicate.Builder anyToolWithHead(String material) {
        return ItemPredicate.Builder.item().withComponents(DataComponentMatchers.Builder.components()
                .partial(HeadMaterialPredicate.TYPE.get(), new HeadMaterialPredicate(id(material))).build());
    }

    /** A Track B ore's raw drop, or the ore itself: a silk-touched one can go straight into the smeltery. */
    private ItemPredicate.Builder ore(String id) {
        return anyOf(ForgeweaveItems.trackBRawItem(id), ForgeweaveItems.trackBOreItem(id));
    }

    private static TagKey<Item> common(String path) {
        return TagKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath("c", path));
    }

    private static Criterion<InventoryChangeTrigger.TriggerInstance> owns(ItemLike item) {
        return InventoryChangeTrigger.TriggerInstance.hasItems(item);
    }

    private static Criterion<InventoryChangeTrigger.TriggerInstance> owns(ItemPredicate.Builder predicate) {
        return InventoryChangeTrigger.TriggerInstance.hasItems(predicate);
    }

    /** Right-clicking one of {@code controllers} while its structure stands, which is what opens its screen. */
    private Criterion<DefaultBlockInteractionTrigger.TriggerInstance> opensFormed(Block... controllers) {
        Holder<LootItemCondition> formed = Holder.direct(LocationCheck.checkLocation(
                LocationPredicate.Builder.location().setBlock(BlockPredicate.Builder.block().of(blocks, controllers)
                        .setProperties(StatePropertiesPredicate.Builder.properties()
                                .hasProperty(SmelteryControllerBlock.ACTIVE, true)))).build());
        return CriteriaTriggers.DEFAULT_BLOCK_USE.createCriterion(
                new DefaultBlockInteractionTrigger.TriggerInstance(Optional.empty(), Optional.of(formed)));
    }

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(Forgeweave.MODID, path);
    }

    /** One step of the tree. Its child methods return the child, so a strand reads top to bottom. */
    private static final class Node {
        private final List<Node> tree;
        private final Node parent;
        private final Identifier id;
        private final String langKey;
        private final ItemStackTemplate icon;
        private final AdvancementType type;
        private final Map<String, Criterion<?>> criteria = new LinkedHashMap<>();
        private AdvancementRequirements.Strategy strategy = AdvancementRequirements.Strategy.AND;
        /** The toggles this step needs on, its own and those it inherits. */
        private final TreeSet<String> gates = new TreeSet<>();
        /** The parent to use while a toggle is off, by toggle. */
        private final Map<String, Node> fallbacks = new LinkedHashMap<>();

        private Node(List<Node> tree, Node parent, String path, String langKey, ItemStackTemplate icon, AdvancementType type) {
            this.tree = tree;
            this.parent = parent;
            this.id = id(path);
            this.langKey = langKey;
            this.icon = icon;
            this.type = type;
            if (parent != null) {
                gates.addAll(parent.gates);
            }
            tree.add(this);
        }

        Node task(String path, String langKey, ItemLike icon) {
            return task(path, langKey, new ItemStackTemplate(icon.asItem()));
        }

        Node task(String path, String langKey, ItemStackTemplate icon) {
            return new Node(tree, this, path, langKey, icon, AdvancementType.TASK);
        }

        Node goal(String path, String langKey, ItemStackTemplate icon) {
            return new Node(tree, this, path, langKey, icon, AdvancementType.GOAL);
        }

        Node challenge(String path, String langKey, ItemLike icon) {
            return challenge(path, langKey, new ItemStackTemplate(icon.asItem()));
        }

        Node challenge(String path, String langKey, ItemStackTemplate icon) {
            return new Node(tree, this, path, langKey, icon, AdvancementType.CHALLENGE);
        }

        /** A task to have {@code item}, which is also its icon. */
        Node owning(String path, String langKey, ItemLike item) {
            return task(path, langKey, item).criterion("has_item", owns(item));
        }

        /** Not loaded, along with everything below it, while {@code toggle} is off. Call before adding children. */
        Node needs(String toggle) {
            gates.add(toggle);
            return this;
        }

        /** Hangs from {@code fallback} while {@code toggle} is off, instead of going away with its parent. */
        Node whenOff(String toggle, Node fallback) {
            gates.remove(toggle);
            fallbacks.put(toggle, fallback);
            return this;
        }

        Node criterion(String name, Criterion<?> criterion) {
            criteria.put(name, criterion);
            return this;
        }

        Node fires(DeferredHolder<CriterionTrigger<?>, SimpleForgeweaveTrigger> trigger) {
            return criterion("triggered",
                    trigger.get().createCriterion(new SimpleForgeweaveTrigger.TriggerInstance(Optional.empty())));
        }

        /** One criterion is enough, rather than all of them. */
        Node anyCriterion() {
            strategy = AdvancementRequirements.Strategy.OR;
            return this;
        }

        private Advancement build(Node parent) {
            Advancement.Builder builder = Advancement.Builder.advancement()
                    .requirements(strategy);
            if (parent == null) {
                builder.rootDisplay(icon, text("title"), text("description"),
                        Identifier.withDefaultNamespace(ROOT_BACKGROUND), type, true, true, false);
            } else {
                builder.parent(new AdvancementHolder(parent.id, null))
                        .display(icon, text("title"), text("description"), type, true, true, false);
            }
            criteria.forEach(builder::addCriterion);
            return builder.build(id).value();
        }

        private Component text(String suffix) {
            return Component.translatable("advancements.forgeweave." + langKey + "." + suffix);
        }
    }
}
